package com.itu.achat_vente_stock.entities;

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
@Table(name = "validations_besoins")
public class ValidationBesoin {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "besoin_id", nullable = false)
    private Besoin besoin;

    @ManyToOne(optional = false)
    @JoinColumn(name = "validateur_id", nullable = false)
    private Utilisateur validateur;

    @Column(nullable = false, length = 20)
    private String decision;

    @Column(name = "date_validation", nullable = false, insertable = false, updatable = false)
    private LocalDateTime dateValidation;

    private String motif;

    protected ValidationBesoin() {
    }

    public ValidationBesoin(Besoin besoin, Utilisateur validateur, String decision, String motif) {
        this.besoin = besoin;
        this.validateur = validateur;
        this.decision = decision;
        this.motif = motif;
    }

    public Integer getId() {
        return id;
    }

    public Besoin getBesoin() {
        return besoin;
    }

    public Utilisateur getValidateur() {
        return validateur;
    }

    public String getDecision() {
        return decision;
    }

    public LocalDateTime getDateValidation() {
        return dateValidation;
    }

    public String getMotif() {
        return motif;
    }
}
