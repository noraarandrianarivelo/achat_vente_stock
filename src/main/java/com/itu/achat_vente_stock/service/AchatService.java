package com.itu.achat_vente_stock.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.NoSuchElementException;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.itu.achat_vente_stock.entities.Produit;
import com.itu.achat_vente_stock.repository.BesoinRepository;
import com.itu.achat_vente_stock.repository.ProduitRepository;
import com.itu.achat_vente_stock.repository.StockRepository;
import com.itu.achat_vente_stock.repository.StockRepository.SituationBesoin;
import com.itu.achat_vente_stock.repository.UtilisateurRepository;

@Service
public class AchatService {

    private final UtilisateurRepository utilisateurs;
    private final ProduitRepository produits;
    private final BesoinRepository besoins;
    private final StockRepository stock;

    public AchatService(UtilisateurRepository utilisateurs, ProduitRepository produits,
                        BesoinRepository besoins, StockRepository stock) {
        this.utilisateurs = utilisateurs;
        this.produits = produits;
        this.besoins = besoins;
        this.stock = stock;
    }

    public void verifierAcheteur(int utilisateurId) {
        var utilisateur = utilisateurs.findById(utilisateurId).orElse(null);
        if (utilisateur == null || !"ACHETEUR".equals(utilisateur.getRole().getNom())) {
            throw new SecurityException("Accès réservé au service Achats.");
        }
    }

    public List<Produit> listerProduits() {
        return produits.findAll(Sort.by("nom", "id"));
    }

    public Produit produit(int id) {
        return produits.findById(id).filter(Produit::isActif)
                .orElseThrow(() -> new NoSuchElementException("Produit actif introuvable."));
    }

    @Transactional
    public void enregistrerProduit(Integer id, String nom, String unite, boolean matierePremiere) {
        nom = nom.strip();
        unite = unite.strip();
        if (nom.isEmpty() || nom.length() > 150 || unite.isEmpty() || unite.length() > 30) {
            throw new IllegalArgumentException("Indiquez un nom de 1 à 150 caractères et une unité de 1 à 30 caractères.");
        }
        if (id == null) {
            produits.save(new Produit(null, nom, unite, matierePremiere));
        } else {
            produitActifVerrouille(id).modifier(nom, unite, matierePremiere);
        }
    }

    @Transactional
    public void archiverProduit(int id) {
        produitActifVerrouille(id).archiver();
    }

    private Produit produitActifVerrouille(int id) {
        return produits.findByIdForUpdate(id).filter(Produit::isActif)
                .orElseThrow(() -> new NoSuchElementException("Produit actif introuvable."));
    }

    public List<SituationBesoin> besoinsApprouves() {
        return stock.besoinsApprouves();
    }

    @Transactional
    public boolean distribuer(int besoinId, int utilisateurId, BigDecimal quantite, BigDecimal dejaDistribuee) {
        var besoin = besoins.findByIdForUpdate(besoinId)
                .orElseThrow(() -> new NoSuchElementException("Besoin introuvable."));
        if (!"APPROUVE".equals(besoin.getStatut())) {
            throw new IllegalStateException("Ce besoin ne peut plus être distribué.");
        }
        var distribuee = stock.quantiteDistribuee(besoinId);
        var restante = besoin.getQuantite().subtract(distribuee);
        if (distribuee.compareTo(dejaDistribuee) != 0) {
            throw new IllegalStateException("Une distribution a déjà modifié ce besoin. Vérifiez les nouvelles quantités.");
        }
        if (quantite.signum() <= 0 || quantite.compareTo(restante) > 0
                || quantite.stripTrailingZeros().scale() > 3) {
            throw new IllegalArgumentException("Quantité à distribuer invalide.");
        }
        if (!stock.debiter(besoin.getProduit().getId(), quantite)) {
            throw new IllegalStateException("Le stock disponible a changé. Vérifiez les nouvelles quantités.");
        }
        stock.enregistrerDistribution(besoinId, utilisateurId, quantite);
        boolean satisfait = quantite.compareTo(restante) == 0;
        if (satisfait) {
            besoin.setStatut("SATISFAIT");
        }
        return satisfait;
    }
}
