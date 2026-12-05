package com.itu.achat_vente_stock.entities;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "besoins")
public class Besoin {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "demandeur_id", nullable = false)
    private Utilisateur demandeur;

    @ManyToOne(optional = false)
    @JoinColumn(name = "departement_id", nullable = false)
    private Departement departement;

    @ManyToOne(optional = false)
    @JoinColumn(name = "produit_id", nullable = false)
    private Produit produit;

    @Column(nullable = false, precision = 12, scale = 3)
    private BigDecimal quantite;

    @Column(name = "date_souhaitee", nullable = false)
    private LocalDate dateSouhaitee;

    @Column(name = "motif_demande", nullable = false)
    private String motifDemande;

    // La base fournit CURRENT_TIMESTAMP à l'insertion.
    @Column(name = "date_creation", nullable = false, insertable = false, updatable = false)
    private LocalDateTime dateCreation;

    @Column(nullable = false, length = 30)
    private String statut;

    protected Besoin() {
    }

    public Besoin(Utilisateur demandeur, Produit produit, BigDecimal quantite,
                  LocalDate dateSouhaitee, String motifDemande) {
        this.demandeur = demandeur;
        this.departement = demandeur.getDepartement();
        this.produit = produit;
        this.quantite = quantite;
        this.dateSouhaitee = dateSouhaitee;
        this.motifDemande = motifDemande;
        this.statut = "ENVOYE";
    }

    public Integer getId() {
        return id;
    }

    public Utilisateur getDemandeur() {
        return demandeur;
    }

    public Departement getDepartement() {
        return departement;
    }

    public Produit getProduit() {
        return produit;
    }

    public BigDecimal getQuantite() {
        return quantite;
    }

    public LocalDate getDateSouhaitee() {
        return dateSouhaitee;
    }

    public String getMotifDemande() {
        return motifDemande;
    }

    public LocalDateTime getDateCreation() {
        return dateCreation;
    }

    public String getStatut() {
        return statut;
    }

    public void setStatut(String statut) {
        this.statut = statut;
    }
}
