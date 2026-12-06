package com.itu.achat_vente_stock.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.NoSuchElementException;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.itu.achat_vente_stock.entities.OffreFournisseur;
import com.itu.achat_vente_stock.entities.Produit;
import com.itu.achat_vente_stock.repository.FournisseurRepository;
import com.itu.achat_vente_stock.repository.OffreFournisseurRepository;
import com.itu.achat_vente_stock.repository.ProduitRepository;

@Service
public class OffreService {

    private final OffreFournisseurRepository offres;
    private final FournisseurRepository fournisseurs;
    private final ProduitRepository produits;

    public OffreService(OffreFournisseurRepository offres, FournisseurRepository fournisseurs,
                        ProduitRepository produits) {
        this.offres = offres;
        this.fournisseurs = fournisseurs;
        this.produits = produits;
    }

    public List<OffreFournisseur> offresDuFournisseur(int fournisseurId) {
        return offres.findByFournisseurIdOrderByProduitNom(fournisseurId);
    }

    // Produits actifs pour lesquels ce fournisseur n'a pas encore d'offre.
    public List<Produit> produitsSansOffre(int fournisseurId) {
        var dejaProposes = offresDuFournisseur(fournisseurId).stream()
                .map(o -> o.getProduit().getId())
                .toList();
        return produits.findAll(Sort.by("nom", "id")).stream()
                .filter(Produit::isActif)
                .filter(p -> !dejaProposes.contains(p.getId()))
                .toList();
    }

    // L'offre doit appartenir au fournisseur de l'URL.
    public OffreFournisseur offre(int fournisseurId, int offreId) {
        return offres.findById(offreId)
                .filter(o -> o.getFournisseur().getId() == fournisseurId)
                .orElseThrow(() -> new NoSuchElementException("Offre introuvable."));
    }

    @Transactional
    public void enregistrer(int fournisseurId, Integer offreId, Integer produitId, String prix,
                            String livraison, String paiement, String conditions) {
        var prixUnitaire = lirePrix(prix);
        int delaiLivraison = lireJours(livraison, "Le délai de livraison");
        int delaiPaiement = lireJours(paiement, "Le délai de paiement");
        conditions = conditions.strip();
        var conditionsPaiement = conditions.isEmpty() ? null : conditions;

        if (offreId != null) {
            offre(fournisseurId, offreId).modifier(prixUnitaire, delaiLivraison, delaiPaiement, conditionsPaiement);
            return;
        }
        if (produitId == null) {
            throw new IllegalArgumentException("Choisissez un produit.");
        }
        var fournisseur = fournisseurs.findById(fournisseurId)
                .orElseThrow(() -> new NoSuchElementException("Fournisseur introuvable."));
        var produit = produits.findById(produitId).filter(Produit::isActif)
                .orElseThrow(() -> new IllegalArgumentException("Produit actif introuvable."));
        if (offres.existsByFournisseurIdAndProduitId(fournisseurId, produitId)) {
            throw new IllegalArgumentException("Ce fournisseur a déjà une offre pour ce produit. Modifiez-la.");
        }
        offres.save(new OffreFournisseur(fournisseur, produit, prixUnitaire,
                delaiLivraison, delaiPaiement, conditionsPaiement));
    }

    @Transactional
    public void supprimer(int fournisseurId, int offreId) {
        offres.delete(offre(fournisseurId, offreId));
        try {
            offres.flush();
        } catch (DataIntegrityViolationException exception) {
            throw new IllegalStateException("Cette offre est utilisée par une proposition d'achat : modifiez-la au lieu de la supprimer.");
        }
    }

    private static BigDecimal lirePrix(String valeur) {
        try {
            var prix = new BigDecimal(valeur.strip());
            if (prix.signum() <= 0 || prix.stripTrailingZeros().scale() > 2
                    || prix.precision() - prix.scale() > 12) {
                throw new NumberFormatException();
            }
            return prix;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Le prix unitaire doit être un nombre positif avec 2 décimales au plus.");
        }
    }

    private static int lireJours(String valeur, String libelle) {
        try {
            int jours = Integer.parseInt(valeur.strip());
            if (jours < 0 || jours > 3650) {
                throw new NumberFormatException();
            }
            return jours;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(libelle + " doit être un nombre entier de jours entre 0 et 3650.");
        }
    }
}