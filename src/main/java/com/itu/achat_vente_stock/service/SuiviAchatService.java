package com.itu.achat_vente_stock.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.itu.achat_vente_stock.entities.Produit;
import com.itu.achat_vente_stock.repository.CommandeRepository;
import com.itu.achat_vente_stock.repository.CommandeRepository.BonCommande;
import com.itu.achat_vente_stock.repository.CommandeRepository.Commande;
import com.itu.achat_vente_stock.repository.CommandeRepository.Facture;
import com.itu.achat_vente_stock.repository.CommandeRepository.Reception;
import com.itu.achat_vente_stock.repository.CommandeRepository.StatutPaiement;
import com.itu.achat_vente_stock.repository.ProduitRepository;
import com.itu.achat_vente_stock.repository.UtilisateurRepository;

@Service
public class SuiviAchatService {

    public static final String ROLE_MAGASINIER = "MAGASINIER";

    private final CommandeRepository commandes;
    private final ProduitRepository produits;
    private final UtilisateurRepository utilisateurs;

    public SuiviAchatService(CommandeRepository commandes, ProduitRepository produits,
                             UtilisateurRepository utilisateurs) {
        this.commandes = commandes;
        this.produits = produits;
        this.utilisateurs = utilisateurs;
    }

    public void verifierRole(int utilisateurId, String role) {
        var utilisateur = utilisateurs.findById(utilisateurId)
                .orElseThrow(() -> new SecurityException("Utilisateur introuvable."));
        if (!role.equals(utilisateur.getRole().getNom())) {
            throw new SecurityException("Votre rôle ne permet pas d'accéder à cette page.");
        }
    }

    public List<Commande> commandes() {
        return commandes.listerCommandes();
    }

    public List<BonCommande> bonsCommande() {
        return commandes.listerBonsCommande();
    }

    public List<Produit> produits() {
        return produits.findAll(Sort.by("nom"));
    }

    public List<Reception> receptions() {
        return commandes.listerReceptions();
    }

    public List<Facture> factures() {
        return commandes.listerFactures();
    }

    @Transactional
    public void enregistrerReception(int utilisateurId, int commandeId, int produitId, String libelle,
                                     BigDecimal recue, BigDecimal acceptee, String observation, UUID jeton) {
        verifierRole(utilisateurId, ROLE_MAGASINIER);
        var commande = commandes.verrouillerCommande(commandeId);
        if (commandes.receptionDejaSaisie(jeton)) {
            return;
        }
        String articleHorsCatalogue = verifierArticle(produitId, libelle);
        verifierNombre(recue, 9, 3, false, "Quantité reçue");
        observation = observation.strip();
        if (observation.length() > 1000) {
            throw new IllegalArgumentException("Limitez l'observation à 1000 caractères.");
        }

        BigDecimal maximum = commande.produitId() == produitId
                ? recue.min(commande.resteALivrer()) : BigDecimal.ZERO;
        if (acceptee == null) {
            acceptee = maximum;
        }
        verifierNombre(acceptee, 9, 3, true, "Quantité acceptée");
        if (acceptee.compareTo(maximum) > 0) {
            throw new IllegalArgumentException("La quantité acceptée ne peut dépasser " + maximum.stripTrailingZeros()
                    .toPlainString() + ". Seule la quantité conforme restant à livrer peut être acceptée.");
        }
        if (acceptee.compareTo(recue) < 0 && observation.isBlank()) {
            throw new IllegalArgumentException("Indiquez une observation pour les marchandises refusées ou non conformes.");
        }

        commandes.enregistrerReception(commandeId, produitId == 0 ? null : produitId, articleHorsCatalogue,
                utilisateurId, recue, acceptee, observation, jeton);
        commande = commandes.commande(commandeId);
        commandes.marquerReception(commande);
        rapprocherFactures(commande);
    }

    @Transactional
    public void enregistrerFacture(int utilisateurId, int commandeId, int produitId, String libelle, String numero,
                                   LocalDate date, BigDecimal quantite, BigDecimal montant) {
        verifierRole(utilisateurId, PropositionService.ROLE_FINANCE);
        var commande = commandes.verrouillerCommande(commandeId);
        String articleHorsCatalogue = verifierArticle(produitId, libelle);
        numero = numero.strip();
        if (numero.isEmpty() || numero.length() > 100) {
            throw new IllegalArgumentException("Indiquez un numéro de facture de 1 à 100 caractères.");
        }
        verifierNombre(quantite, 9, 3, false, "Quantité facturée");
        verifierNombre(montant, 14, 2, false, "Montant facturé");
        if (commandes.facturesPourRapprochement(commandeId).stream()
                .anyMatch(facture -> facture.statutPaiement() == StatutPaiement.HISTORIQUE)) {
            throw new IllegalStateException("Une facture antérieure à ce circuit existe pour cette commande.");
        }
        boolean enregistree = commandes.enregistrerFacture(commandeId, produitId == 0 ? null : produitId,
                articleHorsCatalogue, utilisateurId, numero, date, quantite, montant);
        if (!enregistree) {
            throw new IllegalArgumentException("Ce numéro de facture est déjà enregistré pour cette commande.");
        }
        rapprocherFactures(commande);
    }

    private void rapprocherFactures(Commande commande) {
        BigDecimal disponible = commande.quantiteAcceptee().min(commande.quantite());
        for (Facture facture : commandes.facturesPourRapprochement(commande.id())) {
            if (facture.statutPaiement() == StatutPaiement.HISTORIQUE) {
                continue;
            }
            if (facture.produitId() == null || facture.produitId() != commande.produitId()) {
                bloquer(facture, "L’article facturé diffère de l’article commandé.");
                continue;
            }
            if (commande.receptionEnregistree() && commande.quantiteAcceptee().signum() == 0) {
                bloquer(facture, "Aucune marchandise conforme n’a été acceptée à la réception.");
                continue;
            }
            if (disponible.signum() == 0) {
                if (commande.resteALivrer().signum() == 0) {
                    bloquer(facture, "Les quantités réceptionnées sont déjà rapprochées d’autres factures.");
                } else {
                    commandes.enregistrerRapprochement(facture.id(), StatutPaiement.EN_ATTENTE,
                            BigDecimal.ZERO, BigDecimal.ZERO, null);
                }
                continue;
            }
            BigDecimal quantite = disponible.min(facture.quantiteFacturee());
            BigDecimal montant = facture.montant().multiply(quantite)
                    .divide(facture.quantiteFacturee(), 2, RoundingMode.HALF_UP);
            StatutPaiement statut = quantite.compareTo(facture.quantiteFacturee()) == 0
                    ? StatutPaiement.AUTORISE : StatutPaiement.PARTIEL;
            commandes.enregistrerRapprochement(facture.id(), statut, quantite, montant, null);
            disponible = disponible.subtract(quantite);
        }
    }

    private void bloquer(Facture facture, String motif) {
        commandes.enregistrerRapprochement(facture.id(), StatutPaiement.BLOQUE,
                BigDecimal.ZERO, BigDecimal.ZERO, motif);
    }

    private String verifierArticle(int produitId, String libelle) {
        if (produitId == 0) {
            String article = libelle.strip();
            if (article.isEmpty() || article.length() > 150) {
                throw new IllegalArgumentException("Indiquez le libellé de l’article hors catalogue (1 à 150 caractères).");
            }
            return article;
        }
        if (!produits.existsById(produitId)) {
            throw new IllegalArgumentException("Sélectionnez un article existant.");
        }
        return null;
    }

    private void verifierNombre(BigDecimal valeur, int chiffresEntiers, int decimales, boolean zeroAutorise, String champ) {
        var normalisee = valeur.stripTrailingZeros();
        if (valeur.signum() < 0 || (!zeroAutorise && valeur.signum() == 0) || normalisee.scale() > decimales
                || (long) normalisee.precision() - normalisee.scale() > chiffresEntiers) {
            throw new IllegalArgumentException(champ + " invalide. Vérifiez la valeur et le nombre de décimales.");
        }
    }

    public List<Commande> commandesAvecResteALivrer() {
        return commandes.listerCommandes().stream()
                .filter(commande -> commande.resteALivrer().signum() > 0)
                .toList();
    }
}
