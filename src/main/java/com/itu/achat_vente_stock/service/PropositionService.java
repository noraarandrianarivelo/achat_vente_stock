package com.itu.achat_vente_stock.service;

import java.util.List;
import java.util.NoSuchElementException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.itu.achat_vente_stock.entities.PropositionAchat;
import com.itu.achat_vente_stock.entities.PropositionAchat.DecisionFinanciere;
import com.itu.achat_vente_stock.entities.Utilisateur;
import com.itu.achat_vente_stock.repository.BesoinRepository;
import com.itu.achat_vente_stock.repository.CommandeRepository;
import com.itu.achat_vente_stock.repository.PropositionAchatRepository;
import com.itu.achat_vente_stock.repository.StockRepository;
import com.itu.achat_vente_stock.repository.StockRepository.SituationBesoin;
import com.itu.achat_vente_stock.repository.UtilisateurRepository;
import com.itu.achat_vente_stock.service.ComparaisonService.ResultatComparaison;

@Service
public class PropositionService {

    public static final String ROLE_DIRECTION = "DIRECTEUR_GENERAL";
    public static final String ROLE_FINANCE = "DIRECTEUR_FINANCIER";

    private final BesoinRepository besoins;
    private final StockRepository stock;
    private final UtilisateurRepository utilisateurs;
    private final PropositionAchatRepository propositions;
    private final ComparaisonService comparaison;
    private final CommandeRepository commandes;

    public PropositionService(BesoinRepository besoins, StockRepository stock, UtilisateurRepository utilisateurs,
                              PropositionAchatRepository propositions, ComparaisonService comparaison,
                              CommandeRepository commandes) {
        this.besoins = besoins;
        this.stock = stock;
        this.utilisateurs = utilisateurs;
        this.propositions = propositions;
        this.comparaison = comparaison;
        this.commandes = commandes;
    }

    // Situation calculée par la Personne 2 (demandé, distribué, stock, manquant).
    public SituationBesoin situation(int besoinId) {
        return stock.besoinsApprouves().stream()
                .filter(s -> s.id() == besoinId)
                .findFirst()
                .orElseThrow(() -> new NoSuchElementException("Besoin approuvé introuvable."));
    }

    // Compare les fournisseurs pour la quantité manquante du besoin.
    public ResultatComparaison comparerPourBesoin(SituationBesoin situation) {
        if (situation.distribuable().signum() > 0) {
            throw new IllegalStateException(
                    "Du stock est disponible pour ce besoin : distribuez-le d'abord, puis achetez le manquant.");
        }
        if (situation.manquante().signum() == 0) {
            throw new IllegalStateException("Ce besoin n'a aucune quantité manquante.");
        }
        var besoin = besoins.findById(situation.id())
                .orElseThrow(() -> new NoSuchElementException("Besoin introuvable."));
        return comparaison.comparer(besoin.getProduit().getId(), situation.manquante());
    }

    @Transactional
    public PropositionAchat choisir(int besoinId, int offreId, int acheteurId) {
        // Verrou : deux acheteurs ne peuvent pas choisir en même temps pour le même besoin.
        var besoin = besoins.findByIdForUpdate(besoinId)
                .orElseThrow(() -> new NoSuchElementException("Besoin introuvable."));
        if (!"APPROUVE".equals(besoin.getStatut())) {
            throw new IllegalStateException("Ce besoin n'attend plus d'achat.");
        }

        // On refait la comparaison côté serveur : on ne fait jamais confiance au formulaire.
        var situation = situation(besoinId);
        var resultat = comparerPourBesoin(situation);
        if (!resultat.suffisant()) {
            throw new IllegalStateException("Il faut au moins " + resultat.parametres().getNbMinFournisseurs()
                    + " fournisseurs actifs pour ce produit avant de choisir.");
        }
        var choisie = resultat.classement().stream()
                .filter(c -> c.offre().getId() == offreId)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Cette offre ne fait pas partie du classement."));
        var acheteur = utilisateurs.findById(acheteurId)
                .orElseThrow(() -> new NoSuchElementException("Utilisateur introuvable."));

        var proposition = propositions.save(
                new PropositionAchat(besoin, choisie.offre(), acheteur, situation.manquante()));
        besoin.setStatut("EN_ACHAT");
        return proposition;
    }


    public String verifierDirection(int utilisateurId) {
        String role = utilisateur(utilisateurId).getRole().getNom();
        if (!ROLE_DIRECTION.equals(role) && !ROLE_FINANCE.equals(role)) {
            throw new SecurityException("Accès réservé aux directions générale et financière.");
        }
        return role;
    }

    public List<PropositionAchat> lister() {
        return propositions.findAllByOrderByDateCreationDescIdDesc();
    }

    public PropositionAchat proposition(int id) {
        return propositions.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Proposition introuvable."));
    }

    // Classement actuel des offres pour la même quantité : donne à la Direction les écarts entre fournisseurs.
    public ResultatComparaison comparaisonPour(PropositionAchat proposition) {
        return comparaison.comparer(proposition.getBesoin().getProduit().getId(), proposition.getQuantite());
    }

    public String numeroCommande(int propositionId) {
        return commandes.numeroPourProposition(propositionId).orElse(null);
    }

    @Transactional
    public void deciderParFinance(int propositionId, int validateurId, DecisionFinanciere decision, String motif) {
        var validateur = validateur(validateurId, ROLE_FINANCE);
        motif = motif.strip();
        if (motif.isEmpty() || motif.length() > 1000) {
            throw new IllegalArgumentException("Indiquez le motif de la décision (1 à 1000 caractères).");
        }
        if (decision == null) {
            throw new IllegalArgumentException("Choisissez une décision.");
        }
        var proposition = propositionVerrouillee(propositionId);
        verifierAuteur(proposition, validateurId);
        proposition.deciderParFinance(validateur, decision, motif);
    }

    @Transactional
    public String validerParDirection(int propositionId, int validateurId) {
        var validateur = validateur(validateurId, ROLE_DIRECTION);
        var proposition = propositionVerrouillee(propositionId);
        verifierAuteur(proposition, validateurId);
        proposition.validerParDirection(validateur);
        return commandes.creer(propositionId, validateurId);
    }

    @Transactional
    public void refuserParDirection(int propositionId, int validateurId) {
        var validateur = validateur(validateurId, ROLE_DIRECTION);
        var proposition = propositionVerrouillee(propositionId);
        verifierAuteur(proposition, validateurId);
        proposition.refuserParDirection(validateur);
        // Le besoin redevient « approuvé » : l'acheteur peut choisir un autre fournisseur.
        proposition.getBesoin().setStatut("APPROUVE");
    }

    private PropositionAchat propositionVerrouillee(int id) {
        return propositions.findByIdForUpdate(id)
                .orElseThrow(() -> new NoSuchElementException("Proposition introuvable."));
    }

    private void verifierAuteur(PropositionAchat proposition, int validateurId) {
        if (proposition.getAcheteur().getId() == validateurId) {
            throw new SecurityException("Le créateur d'une proposition ne peut pas la valider.");
        }
    }

    private Utilisateur validateur(int validateurId, String role) {
        var utilisateur = utilisateur(validateurId);
        if (!role.equals(utilisateur.getRole().getNom())) {
            throw new SecurityException("Votre rôle ne permet pas d'enregistrer cette décision.");
        }
        return utilisateur;
    }

    private Utilisateur utilisateur(int utilisateurId) {
        return utilisateurs.findById(utilisateurId)
                .orElseThrow(() -> new SecurityException("Utilisateur introuvable."));
    }
}
