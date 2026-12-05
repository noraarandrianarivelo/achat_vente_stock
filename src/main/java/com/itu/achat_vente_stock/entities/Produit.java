package com.itu.achat_vente_stock.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "produits")
public class Produit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, length = 150)
    private String nom;

    @Column(nullable = false, length = 30)
    private String unite;

    @Column(name = "est_matiere_premiere", nullable = false)
    private boolean estMatierePremiere;

    @Column(nullable = false)
    private boolean actif = true;

    protected Produit() {
    }

    public Produit(Integer id, String nom, String unite, boolean estMatierePremiere) {
        this.id = id;
        modifier(nom, unite, estMatierePremiere);
    }

    public void modifier(String nom, String unite, boolean estMatierePremiere) {
        this.nom = nom;
        this.unite = unite;
        this.estMatierePremiere = estMatierePremiere;
    }

    public boolean isActif() {
        return actif;
    }

    public void archiver() {
        actif = false;
    }

    public Integer getId() {
        return id;
    }

    public String getNom() {
        return nom;
    }

    public String getUnite() {
        return unite;
    }

    public boolean isMatierePremiere() {
        return estMatierePremiere;
    }
}
