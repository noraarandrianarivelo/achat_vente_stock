package com.itu.achat_vente_stock.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.NoSuchElementException;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.itu.achat_vente_stock.entities.Besoin;
import com.itu.achat_vente_stock.entities.Produit;
import com.itu.achat_vente_stock.entities.Utilisateur;
import com.itu.achat_vente_stock.entities.ValidationBesoin;
import com.itu.achat_vente_stock.repository.BesoinRepository;
import com.itu.achat_vente_stock.repository.ProduitRepository;
import com.itu.achat_vente_stock.repository.UtilisateurRepository;
import com.itu.achat_vente_stock.repository.ValidationBesoinRepository;

@Service
public class BesoinService {

    private final BesoinRepository besoins;
    private final ProduitRepository produits;
    private final UtilisateurRepository utilisateurs;
    private final ValidationBesoinRepository validations;

    public BesoinService(BesoinRepository besoins, ProduitRepository produits, UtilisateurRepository utilisateurs,
                         ValidationBesoinRepository validations) {
        this.besoins = besoins;
        this.produits = produits;
        this.utilisateurs = utilisateurs;
        this.validations = validations;
    }

    public List<Produit> listerProduits(Integer utilisateurId) {
        var utilisateur = utilisateurs.findById(utilisateurId).orElse(null);
        if (utilisateur == null) {
            return List.of();
        }
        if ("Achats".equalsIgnoreCase(utilisateur.getDepartement().getNom())) {
            return produits.findAll(Sort.by("nom")).stream().filter(Produit::isActif).toList();
        }
        return produits.findByEstMatierePremiereFalse(Sort.by("nom")).stream().filter(Produit::isActif).toList();
    }

    @Transactional(readOnly = true)
    public List<Besoin> listerEnAttente(Integer utilisateurId) {
        var utilisateur = trouverChef(utilisateurId);
        return besoins.findByDepartementIdAndStatut(utilisateur.getDepartement().getId(),
                "ENVOYE", Sort.by("dateCreation", "id"));
    }

    @Transactional(readOnly = true)
    public Besoin detailsPourChef(Integer utilisateurId, Integer besoinId) {
        var chef = trouverChef(utilisateurId);
        var besoin = besoins.findById(besoinId)
                .orElseThrow(() -> new NoSuchElementException("Besoin introuvable."));
        verifierDepartement(chef, besoin);
        return besoin;
    }

    @Transactional
    public void valider(Integer utilisateurId, Integer besoinId, String decision, String motif) {
        var chef = trouverChef(utilisateurId);
        if (!"APPROUVE".equals(decision) && !"REFUSE".equals(decision)) {
            throw new IllegalArgumentException("Choisissez Accepter ou Refuser.");
        }
        motif = motif == null ? "" : motif.strip();
        if ("REFUSE".equals(decision) && motif.isBlank()) {
            throw new IllegalArgumentException("Le motif est obligatoire en cas de refus.");
        }

        var besoin = besoins.findByIdForUpdate(besoinId)
                .orElseThrow(() -> new NoSuchElementException("Besoin introuvable."));
        verifierDepartement(chef, besoin);
        if (!"ENVOYE".equals(besoin.getStatut())) {
            throw new IllegalStateException("Ce besoin a déjà été traité.");
        }
        validations.save(new ValidationBesoin(besoin, chef, decision, motif));
        besoin.setStatut(decision);
    }

    private Utilisateur trouverChef(Integer utilisateurId) {
        var utilisateur = utilisateurs.findById(utilisateurId).orElse(null);
        if (utilisateur == null || !"CHEF_DEPARTEMENT".equals(utilisateur.getRole().getNom())) {
            throw new SecurityException("Accès réservé aux chefs de département.");
        }
        return utilisateur;
    }

    private void verifierDepartement(Utilisateur chef, Besoin besoin) {
        if (!chef.getDepartement().getId().equals(besoin.getDepartement().getId())) {
            throw new SecurityException("Ce besoin appartient à un autre département.");
        }
    }

    @Transactional
    public Besoin creer(Integer utilisateurId, Integer produitId, BigDecimal quantite,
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
        var produit = produits.findById(produitId).filter(Produit::isActif)
                .orElseThrow(() -> new IllegalArgumentException("Le produit sélectionné n'existe pas."));
        if (produit.isMatierePremiere() && !"Achats".equalsIgnoreCase(demandeur.getDepartement().getNom())) {
            throw new IllegalArgumentException("Seul le département Achats peut demander des matières premières.");
        }
        return besoins.save(new Besoin(demandeur, produit, quantite, dateSouhaitee, motifDemande.strip()));
    }
}
