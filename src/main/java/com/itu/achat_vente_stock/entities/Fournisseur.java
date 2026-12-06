package com.itu.achat_vente_stock.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "fournisseurs")
public class Fournisseur {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, length = 150)
    private String nom;

    @Column(length = 30)
    private String telephone;

    @Column(length = 150)
    private String email;

    private String adresse;

    @Column(nullable = false)
    private boolean actif = true;

    protected Fournisseur() {
    }

    public Fournisseur(String nom, String telephone, String email, String adresse) {
        modifier(nom, telephone, email, adresse);
    }

    public void modifier(String nom, String telephone, String email, String adresse) {
        this.nom = nom;
        this.telephone = telephone;
        this.email = email;
        this.adresse = adresse;
    }

    public void desactiver() {
        actif = false;
    }

    public void activer() {
        actif = true;
    }

    public Integer getId() {
        return id;
    }

    public String getNom() {
        return nom;
    }

    public String getTelephone() {
        return telephone;
    }

    public String getEmail() {
        return email;
    }

    public String getAdresse() {
        return adresse;
    }

    public boolean isActif() {
        return actif;
    }
}