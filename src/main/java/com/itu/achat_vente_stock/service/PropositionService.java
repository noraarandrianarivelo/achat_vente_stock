package com.itu.achat_vente_stock.service;

import java.util.List;
import java.util.NoSuchElementException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.itu.achat_vente_stock.entities.PropositionAchat;
import com.itu.achat_vente_stock.repository.BesoinRepository;
import com.itu.achat_vente_stock.repository.PropositionAchatRepository;
import com.itu.achat_vente_stock.repository.StockRepository;
import com.itu.achat_vente_stock.repository.StockRepository.SituationBesoin;
import com.itu.achat_vente_stock.repository.UtilisateurRepository;
import com.itu.achat_vente_stock.service.ComparaisonService.ResultatComparaison;
import com.itu.achat_vente_stock.entities.Utilisateur;

@Service
public class PropositionService {

    private final BesoinRepository besoins;
    private final StockRepository stock;
    private final UtilisateurRepository utilisateurs;
    private final PropositionAchatRepository propositions;
    private final ComparaisonService comparaison;

    public PropositionService(BesoinRepository besoins, StockRepository stock, UtilisateurRepository utilisateurs,
                              PropositionAchatRepository propositions, ComparaisonService comparaison) {
        this.besoins = besoins;
        this.stock = stock;
        this.utilisateurs = utilisateurs;
        this.propositions = propositions;
        this.comparaison = comparaison;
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


    // ===== Validation par la Direction (étape 9) =====

    public static final String ROLE_DIRECTION = "DIRECTEUR_GENERAL";

    public void verifierDirection(int utilisateurId) {
        var utilisateur = utilisateurs.findById(utilisateurId).orElse(null);
        if (utilisateur == null || !ROLE_DIRECTION.equals(utilisateur.getRole().getNom())) {
            throw new SecurityException("Accès réservé à la Direction générale.");
        }
    }

    public List<PropositionAchat> aValiderParDirection() {
        return propositions.findByStatutAndValidateurDirectionIsNullOrderByDateCreationAscIdAsc(PropositionAchat.A_VALIDER);
    }

    public PropositionAchat proposition(int id) {
        return propositions.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Proposition introuvable."));
    }

    // Classement actuel des offres pour la même quantité : donne à la Direction les écarts entre fournisseurs.
    public ResultatComparaison comparaisonPour(PropositionAchat proposition) {
        return comparaison.comparer(proposition.getBesoin().getProduit().getId(), proposition.getQuantite());
    }

    @Transactional
    public void validerParDirection(int propositionId, int validateurId) {
        var proposition = propositionVerrouillee(propositionId);
        proposition.validerParDirection(validateur(proposition, validateurId));
    }

    @Transactional
    public void refuserParDirection(int propositionId, int validateurId, String motif) {
        motif = motif.strip();
        if (motif.isEmpty() || motif.length() > 1000) {
            throw new IllegalArgumentException("Indiquez le motif du refus (1 à 1000 caractères).");
        }
        var proposition = propositionVerrouillee(propositionId);
        proposition.refuserParDirection(validateur(proposition, validateurId), motif);
        // Le besoin redevient « approuvé » : l'acheteur peut choisir un autre fournisseur.
        proposition.getBesoin().setStatut("APPROUVE");
    }

    private PropositionAchat propositionVerrouillee(int id) {
        return propositions.findByIdForUpdate(id)
                .orElseThrow(() -> new NoSuchElementException("Proposition introuvable."));
    }

    // Contrôle côté serveur : le validateur ne peut pas être celui qui a créé la proposition.
    private Utilisateur validateur(PropositionAchat proposition, int validateurId) {
        if (proposition.getAcheteur().getId() == validateurId) {
            throw new SecurityException("Le créateur d'une proposition ne peut pas la valider.");
        }
        return utilisateurs.findById(validateurId)
                .orElseThrow(() -> new NoSuchElementException("Utilisateur introuvable."));
    }
}