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
import com.itu.achat_vente_stock.repository.StockRepository;
import com.itu.achat_vente_stock.repository.UtilisateurRepository;

@Service
public class SuiviAchatService {

    public static final String ROLE_MAGASINIER = "MAGASINIER";

    private final CommandeRepository commandes;
    private final ProduitRepository produits;
    private final UtilisateurRepository utilisateurs;
    private final StockRepository stock;

    public SuiviAchatService(CommandeRepository commandes, ProduitRepository produits,
                             UtilisateurRepository utilisateurs, StockRepository stock) {
        this.commandes = commandes;
        this.produits = produits;
        this.utilisateurs = utilisateurs;
        this.stock = stock;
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

    public byte[] facturePdf(int utilisateurId, int factureId) {
        return FacturePdf.generer(facture(utilisateurId, factureId));
    }

    public Facture facture(int utilisateurId, int factureId) {
        verifierRole(utilisateurId, PropositionService.ROLE_FINANCE);
        return commandes.facture(factureId);
    }

    public List<CommandeRepository.BonRetour> bonsRetour() {
        return commandes.listerBonsRetour();
    }

    public String verifierAccesBonsRetour(int utilisateurId) {
        String role = utilisateurs.findById(utilisateurId)
                .orElseThrow(() -> new SecurityException("Utilisateur introuvable."))
                .getRole().getNom();
        if (!"ACHETEUR".equals(role) && !ROLE_MAGASINIER.equals(role)) {
            throw new SecurityException("Accès réservé au service Achats et au magasinier.");
        }
        return role;
    }

    @Transactional
    public void deciderBonRetour(int utilisateurId, int bonRetourId, String decision, String motif) {
        verifierRole(utilisateurId, "ACHETEUR");
        if (!"APPROUVE".equals(decision) && !"REFUSE".equals(decision)) {
            throw new IllegalArgumentException("Choisissez approuver ou refuser le bon de retour.");
        }
        motif = motif == null ? "" : motif.strip();
        if (motif.length() > 1000 || ("REFUSE".equals(decision) && motif.isBlank())) {
            throw new IllegalArgumentException("Le refus exige un motif de 1 à 1000 caractères.");
        }
        if (!commandes.deciderBonRetour(bonRetourId, utilisateurId, decision, motif)) {
            throw new IllegalStateException("Ce bon de retour n’est plus en attente de validation.");
        }
    }

    @Transactional
    public void confirmerRetourEffectue(int utilisateurId, int bonRetourId) {
        verifierRole(utilisateurId, ROLE_MAGASINIER);
        if (!commandes.confirmerRetourEffectue(bonRetourId, utilisateurId)) {
            throw new IllegalStateException("Seul un bon approuvé peut être confirmé comme retourné.");
        }
    }

    @Transactional
    public String genererBonRetour(int utilisateurId, int receptionId) {
        verifierRole(utilisateurId, ROLE_MAGASINIER);
        return commandes.creerBonRetourDepuisReception(receptionId, utilisateurId)
                .orElseThrow(() -> new IllegalStateException(
                        "Un nouveau bon ne peut être généré que s’il n’en existe aucun ou si le dernier a été refusé."));
    }

    @Transactional
    public void enregistrerReception(int utilisateurId, int commandeId, int produitId, String libelle,
                                     BigDecimal recue, BigDecimal acceptee, BigDecimal quarantaine,
                                     String observation, UUID jeton) {
        verifierRole(utilisateurId, ROLE_MAGASINIER);
        var commande = commandes.verrouillerCommande(commandeId);
        if (commandes.receptionDejaSaisie(jeton)) {
            return;
        }
        String articleHorsCatalogue = verifierArticle(produitId, libelle);
        verifierNombre(recue, 9, 3, false, "Quantité reçue");
        verifierNombre(quarantaine == null ? BigDecimal.ZERO : quarantaine, 9, 3, true, "Quantité en quarantaine");
        if (quarantaine == null) {
            quarantaine = BigDecimal.ZERO;
        }
        observation = observation.strip();
        if (observation.length() > 1000) {
            throw new IllegalArgumentException("Limitez l'observation à 1000 caractères.");
        }

        boolean articleConforme = commande.produitId() == produitId;
        if (acceptee == null) {
            acceptee = articleConforme ? recue.min(commande.resteALivrer()) : BigDecimal.ZERO;
        }
        verifierNombre(acceptee, 9, 3, true, "Quantité acceptée");

        if (!articleConforme && quarantaine.signum() > 0) {
            throw new IllegalArgumentException("Une quantité en quarantaine ne peut être saisie que pour le produit commandé.");
        }
        if (acceptee.add(quarantaine).compareTo(recue) > 0) {
            throw new IllegalArgumentException("La somme des quantités acceptées et mises en quarantaine ne peut dépasser la quantité reçue.");
        }

        BigDecimal refusee = recue.subtract(acceptee).subtract(quarantaine);
        if (refusee.signum() < 0) {
            throw new IllegalArgumentException("La quantité refusée ne peut pas être négative.");
        }
        if ((!articleConforme || refusee.signum() > 0 || quarantaine.signum() > 0) && observation.isBlank()) {
            throw new IllegalArgumentException("Indiquez une observation pour les marchandises refusées, non conformes ou mises en quarantaine.");
        }

        BigDecimal surplus = articleConforme
                ? acceptee.subtract(commande.resteALivrer()).max(BigDecimal.ZERO)
                : BigDecimal.ZERO;

        commandes.enregistrerReception(commandeId, produitId == 0 ? null : produitId, articleHorsCatalogue,
                utilisateurId, recue, acceptee, quarantaine, surplus, observation, jeton);

        if (refusee.signum() > 0) {
            commandes.receptionPourJeton(jeton).ifPresent(receptionId ->
                    commandes.creerBonRetourDepuisReception(receptionId, utilisateurId));
        }

        if (articleConforme && acceptee.signum() > 0) {
            stock.crediter(produitId, acceptee);
        }
        if (articleConforme && quarantaine.signum() > 0) {
            stock.mettreEnQuarantaine(produitId, quarantaine);
        }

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
            if (facture.quantiteRetournee().signum() > 0
                    && facture.quantiteFacturee().compareTo(disponible) > 0) {
                bloquer(facture, "La facture dépasse les quantités acceptées après déduction des retours ("
                        + facture.quantiteRetournee().stripTrailingZeros().toPlainString() + ").");
                continue;
            }
            if (facture.prixUnitaireCommande() != null
                    && facture.prixUnitaireFacture().compareTo(facture.prixUnitaireCommande()) != 0) {
                bloquer(facture, "Le prix facturé ("
                        + facture.prixUnitaireFacture().toPlainString()
                        + " Ar) diffère du prix convenu ("
                        + facture.prixUnitaireCommande().toPlainString() + " Ar).");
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
                            BigDecimal.ZERO, BigDecimal.ZERO, "En attente de réception conforme.");
                }
                continue;
            }
            if (facture.quantiteFacturee().compareTo(disponible) > 0
                    && commande.resteALivrer().signum() > 0) {
                BigDecimal quantite = disponible;
                BigDecimal montantAutorise = facture.montant().multiply(quantite)
                        .divide(facture.quantiteFacturee(), 2, RoundingMode.HALF_UP);
                commandes.enregistrerRapprochement(facture.id(), StatutPaiement.PARTIEL,
                        quantite, montantAutorise,
                        "Facture supérieure aux quantités actuellement réceptionnées; reliquat en attente.");
                disponible = disponible.subtract(quantite);
                continue;
            }
            if (facture.quantiteFacturee().compareTo(disponible) > 0) {
                bloquer(facture, "La facture dépasse la quantité réceptionnée et acceptée.");
                continue;
            }
            BigDecimal quantite = disponible.min(facture.quantiteFacturee());
            BigDecimal montantAutorise = facture.montant().multiply(quantite)
                    .divide(facture.quantiteFacturee(), 2, RoundingMode.HALF_UP);
            StatutPaiement statut = quantite.compareTo(facture.quantiteFacturee()) == 0
                    ? StatutPaiement.AUTORISE : StatutPaiement.PARTIEL;
            commandes.enregistrerRapprochement(facture.id(), statut, quantite,
                    montantAutorise, null);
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

    public List<Commande> commandesPourFacture() {
        return commandes.listerCommandesPourFacture();
    }
}
