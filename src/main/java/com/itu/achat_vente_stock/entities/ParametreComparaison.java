package com.itu.achat_vente_stock.entities;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "parametres_comparaison")
public class ParametreComparaison {

    // La table ne contient qu'une ligne, toujours avec cet id.
    public static final int ID_UNIQUE = 1;

    @Id
    private Integer id;

    @Column(name = "seuil_ecart_prix_pct", nullable = false, precision = 5, scale = 2)
    private BigDecimal seuilEcartPrixPct;

    @Column(name = "seuil_ecart_livraison_jours", nullable = false)
    private int seuilEcartLivraisonJours;

    @Column(name = "seuil_ecart_paiement_jours", nullable = false)
    private int seuilEcartPaiementJours;

    @Column(name = "nb_min_fournisseurs", nullable = false)
    private int nbMinFournisseurs;

    protected ParametreComparaison() {
    }

    public void modifier(BigDecimal seuilEcartPrixPct, int seuilEcartLivraisonJours,
                         int seuilEcartPaiementJours, int nbMinFournisseurs) {
        this.seuilEcartPrixPct = seuilEcartPrixPct;
        this.seuilEcartLivraisonJours = seuilEcartLivraisonJours;
        this.seuilEcartPaiementJours = seuilEcartPaiementJours;
        this.nbMinFournisseurs = nbMinFournisseurs;
    }

    public Integer getId() {
        return id;
    }

    public BigDecimal getSeuilEcartPrixPct() {
        return seuilEcartPrixPct;
    }

    public int getSeuilEcartLivraisonJours() {
        return seuilEcartLivraisonJours;
    }

    public int getSeuilEcartPaiementJours() {
        return seuilEcartPaiementJours;
    }

    public int getNbMinFournisseurs() {
        return nbMinFournisseurs;
    }
}