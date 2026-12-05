package com.itu.achat_vente_stock.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.itu.achat_vente_stock.entities.Besoin;
import com.itu.achat_vente_stock.entities.Produit;
import com.itu.achat_vente_stock.repository.BesoinRepository;
import com.itu.achat_vente_stock.repository.ProduitRepository;
import com.itu.achat_vente_stock.repository.UtilisateurRepository;

@Service
public class BesoinService {

    private final BesoinRepository besoins;
    private final ProduitRepository produits;
    private final UtilisateurRepository utilisateurs;

    public BesoinService(BesoinRepository besoins, ProduitRepository produits, UtilisateurRepository utilisateurs) {
        this.besoins = besoins;
        this.produits = produits;
        this.utilisateurs = utilisateurs;
    }

    public List<Produit> listerProduits(Integer utilisateurId) {
        var utilisateur = utilisateurs.findById(utilisateurId).orElse(null);
        if (utilisateur == null) {
            return List.of();
        }
        if ("Achats".equalsIgnoreCase(utilisateur.getDepartement().getNom())) {
            return produits.findAll(Sort.by("nom"));
        }
        return produits.findByEstMatierePremiereFalse(Sort.by("nom"));
    }

    @Transactional(readOnly = true)
    public List<Besoin> listerEnAttente(Integer utilisateurId) {
        var utilisateur = utilisateurs.findById(utilisateurId).orElse(null);
        if (utilisateur == null || !"CHEF_DEPARTEMENT".equals(utilisateur.getRole().getNom())) {
            throw new SecurityException("Accès réservé aux chefs de département.");
        }
        return besoins.findByDepartementIdAndStatut(utilisateur.getDepartement().getId(),
                "ENVOYE", Sort.by("dateCreation", "id"));
    }

    @Transactional
    public void creer(Integer utilisateurId, Integer produitId, BigDecimal quantite,
                      LocalDate dateSouhaitee, String motifDemande) {
        if (produitId == null || quantite == null || dateSouhaitee == null
                || motifDemande == null || motifDemande.isBlank()) {
            throw new IllegalArgumentException("Tous les champs sont obligatoires.");
        }
        if (quantite.signum() <= 0 || quantite.stripTrailingZeros().scale() > 3
                || quantite.compareTo(new BigDecimal("999999999.999")) > 0) {
            throw new IllegalArgumentException("La quantité doit être comprise entre 0,001 et 999 999 999,999, avec au maximum trois décimales.");
        }

        var demandeur = utilisateurs.findById(utilisateurId)
                .orElseThrow(() -> new IllegalArgumentException("Utilisateur introuvable. Reconnectez-vous."));
        var produit = produits.findById(produitId)
                .orElseThrow(() -> new IllegalArgumentException("Le produit sélectionné n'existe pas."));
        if (produit.isMatierePremiere() && !"Achats".equalsIgnoreCase(demandeur.getDepartement().getNom())) {
            throw new IllegalArgumentException("Seul le département Achats peut demander des matières premières.");
        }
        besoins.save(new Besoin(demandeur, produit, quantite, dateSouhaitee, motifDemande.strip()));
    }
}
