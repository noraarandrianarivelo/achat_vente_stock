package com.itu.achat_vente_stock.entities;

import java.math.BigDecimal;
import java.math.RoundingMode;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "offres_fournisseurs")
public class OffreFournisseur {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "fournisseur_id", nullable = false)
    private Fournisseur fournisseur;

    @ManyToOne(optional = false)
    @JoinColumn(name = "produit_id", nullable = false)
    private Produit produit;

    @Column(name = "prix_unitaire", nullable = false, precision = 14, scale = 2)
    private BigDecimal prixUnitaire;

    @Column(name = "delai_livraison_jours", nullable = false)
    private int delaiLivraisonJours;

    @Column(name = "delai_paiement_jours", nullable = false)
    private int delaiPaiementJours;

    @Column(name = "conditions_paiement")
    private String conditionsPaiement;

    protected OffreFournisseur() {
    }

    public OffreFournisseur(Fournisseur fournisseur, Produit produit, BigDecimal prixUnitaire,
                            int delaiLivraisonJours, int delaiPaiementJours, String conditionsPaiement) {
        this.fournisseur = fournisseur;
        this.produit = produit;
        modifier(prixUnitaire, delaiLivraisonJours, delaiPaiementJours, conditionsPaiement);
    }

    // Le fournisseur et le produit ne changent pas : c'est le couple UNIQUE de la table.
    public void modifier(BigDecimal prixUnitaire, int delaiLivraisonJours,
                         int delaiPaiementJours, String conditionsPaiement) {
        this.prixUnitaire = prixUnitaire;
        this.delaiLivraisonJours = delaiLivraisonJours;
        this.delaiPaiementJours = delaiPaiementJours;
        this.conditionsPaiement = conditionsPaiement;
    }

    // Coût total pour une quantité donnée, arrondi à 2 décimales.
    public BigDecimal montantTotal(BigDecimal quantite) {
        return prixUnitaire.multiply(quantite).setScale(2, RoundingMode.HALF_UP);
    }

    public Integer getId() {
        return id;
    }

    public Fournisseur getFournisseur() {
        return fournisseur;
    }

    public Produit getProduit() {
        return produit;
    }

    public BigDecimal getPrixUnitaire() {
        return prixUnitaire;
    }

    public int getDelaiLivraisonJours() {
        return delaiLivraisonJours;
    }

    public int getDelaiPaiementJours() {
        return delaiPaiementJours;
    }

    public String getConditionsPaiement() {
        return conditionsPaiement;
    }
}