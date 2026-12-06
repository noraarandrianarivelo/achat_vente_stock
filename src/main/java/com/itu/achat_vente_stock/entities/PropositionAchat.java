package com.itu.achat_vente_stock.entities;

import java.math.BigDecimal;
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
@Table(name = "propositions_achat")
public class PropositionAchat {

    public static final String A_VALIDER = "A_VALIDER";
    public static final String REFUSEE_DIRECTION = "REFUSEE_DIRECTION";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "besoin_id", nullable = false)
    private Besoin besoin;

    @ManyToOne(optional = false)
    @JoinColumn(name = "offre_id", nullable = false)
    private OffreFournisseur offre;

    @ManyToOne(optional = false)
    @JoinColumn(name = "acheteur_id", nullable = false)
    private Utilisateur acheteur;

    // La base fournit CURRENT_TIMESTAMP à l'insertion.
    @Column(name = "date_creation", nullable = false, insertable = false, updatable = false)
    private LocalDateTime dateCreation;

    @Column(nullable = false, length = 30)
    private String statut;

    @ManyToOne
    @JoinColumn(name = "validateur_direction_id")
    private Utilisateur validateurDirection;

    @Column(name = "date_validation_direction")
    private LocalDateTime dateValidationDirection;

    @ManyToOne
    @JoinColumn(name = "validateur_financier_id")
    private Utilisateur validateurFinancier;

    @Column(name = "date_validation_financiere")
    private LocalDateTime dateValidationFinanciere;

    @Column(name = "motif_refus")
    private String motifRefus;

    // Copie des conditions au moment du choix (prix historique).
    @Column(nullable = false, precision = 12, scale = 3)
    private BigDecimal quantite;

    @Column(name = "prix_unitaire", nullable = false, precision = 14, scale = 2)
    private BigDecimal prixUnitaire;

    @Column(name = "montant_total", nullable = false, precision = 16, scale = 2)
    private BigDecimal montantTotal;

    @Column(name = "delai_livraison_jours", nullable = false)
    private int delaiLivraisonJours;

    @Column(name = "delai_paiement_jours", nullable = false)
    private int delaiPaiementJours;

    protected PropositionAchat() {
    }

    public PropositionAchat(Besoin besoin, OffreFournisseur offre, Utilisateur acheteur, BigDecimal quantite) {
        this.besoin = besoin;
        this.offre = offre;
        this.acheteur = acheteur;
        this.quantite = quantite;
        this.prixUnitaire = offre.getPrixUnitaire();
        this.montantTotal = offre.montantTotal(quantite);
        this.delaiLivraisonJours = offre.getDelaiLivraisonJours();
        this.delaiPaiementJours = offre.getDelaiPaiementJours();
        this.statut = A_VALIDER;
    }

        // ===== Décision de la Direction =====

    public boolean isValideeParDirection() {
        return A_VALIDER.equals(statut) && validateurDirection != null;
    }

    public void validerParDirection(Utilisateur validateur) {
        verifierEnAttenteDirection();
        this.validateurDirection = validateur;
        this.dateValidationDirection = LocalDateTime.now();
    }

    public void refuserParDirection(Utilisateur validateur, String motif) {
        verifierEnAttenteDirection();
        this.statut = REFUSEE_DIRECTION;
        this.validateurDirection = validateur;
        this.dateValidationDirection = LocalDateTime.now();
        this.motifRefus = motif;
    }

    private void verifierEnAttenteDirection() {
        if (!A_VALIDER.equals(statut) || validateurDirection != null) {
            throw new IllegalStateException("Cette proposition a déjà été traitée par la Direction.");
        }
    }


    public Integer getId() {
        return id;
    }

    public Besoin getBesoin() {
        return besoin;
    }

    public OffreFournisseur getOffre() {
        return offre;
    }

    public Utilisateur getAcheteur() {
        return acheteur;
    }

    public LocalDateTime getDateCreation() {
        return dateCreation;
    }

    public String getStatut() {
        return statut;
    }

    public Utilisateur getValidateurDirection() {
        return validateurDirection;
    }

    public LocalDateTime getDateValidationDirection() {
        return dateValidationDirection;
    }

    public Utilisateur getValidateurFinancier() {
        return validateurFinancier;
    }

    public LocalDateTime getDateValidationFinanciere() {
        return dateValidationFinanciere;
    }

    public String getMotifRefus() {
        return motifRefus;
    }

    public BigDecimal getQuantite() {
        return quantite;
    }

    public BigDecimal getPrixUnitaire() {
        return prixUnitaire;
    }

    public BigDecimal getMontantTotal() {
        return montantTotal;
    }

    public int getDelaiLivraisonJours() {
        return delaiLivraisonJours;
    }

    public int getDelaiPaiementJours() {
        return delaiPaiementJours;
    }
}