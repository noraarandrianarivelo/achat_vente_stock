package com.itu.achat_vente_stock.repository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class CommandeRepository {

    private static final String COMMANDES = """
            SELECT c.id, c.numero, f.nom AS fournisseur, pr.id AS produit_id, pr.nom AS produit,
                   pr.unite, p.quantite,
                   COALESCE(r.quantite_acceptee, 0) AS quantite_acceptee,
                   COALESCE(r.nb_receptions, 0) > 0 AS reception_enregistree
            FROM bons_commande c
            JOIN propositions_achat p ON p.id = c.proposition_id
            JOIN besoins b ON b.id = p.besoin_id
            JOIN produits pr ON pr.id = b.produit_id
            JOIN offres_fournisseurs o ON o.id = p.offre_id
            JOIN fournisseurs f ON f.id = o.fournisseur_id
            LEFT JOIN LATERAL (
                SELECT COUNT(*) AS nb_receptions,
                       SUM(quantite_acceptee) FILTER (WHERE produit_id = pr.id) AS quantite_acceptee
                FROM receptions WHERE commande_id = c.id
            ) r ON TRUE
            """;

    private static final String BONS_COMMANDE = """
                SELECT c.id, c.numero, c.date_commande, f.nom AS fournisseur, pr.nom AS produit, pr.unite,
                       p.quantite, p.prix_unitaire, p.montant_total, p.delai_livraison_jours, c.statut
                FROM bons_commande c
                JOIN propositions_achat p ON p.id = c.proposition_id
                JOIN besoins b ON b.id = p.besoin_id
                JOIN produits pr ON pr.id = b.produit_id
                JOIN offres_fournisseurs o ON o.id = p.offre_id
                JOIN fournisseurs f ON f.id = o.fournisseur_id
                WHERE p.statut = 'APPROUVEE' AND p.validateur_direction_id IS NOT NULL
            """;

    private static final String FACTURES = """
            SELECT f.id, f.numero, c.numero AS commande, COALESCE(pr.nom, f.article_hors_catalogue) AS produit, f.produit_id,
                   f.quantite_facturee, f.montant, f.date_facture, f.statut_paiement, f.quantite_autorisee,
                   f.montant_autorise, f.motif_blocage,
                   GREATEST(c.quantite - c.quantite_acceptee, 0) AS reste_a_livrer,
                   pa.prix_unitaire AS prix_unitaire_commande,
                   COALESCE(ret.quantite_retournee, 0) AS quantite_retournee
            FROM factures f
            JOIN (%s) c ON c.id = f.commande_id
            LEFT JOIN produits pr ON pr.id = f.produit_id
            JOIN bons_commande bc ON bc.id = f.commande_id
            JOIN propositions_achat pa ON pa.id = bc.proposition_id
            LEFT JOIN LATERAL (
                SELECT SUM(r.quantite_refusee) AS quantite_retournee
                FROM receptions r WHERE r.commande_id = c.id
            ) ret ON TRUE
            """.formatted(COMMANDES);

    private final JdbcClient jdbc;

    public CommandeRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record Commande(int id, String numero, String fournisseur, int produitId, String produit,
                           String unite, BigDecimal quantite, BigDecimal quantiteAcceptee, boolean receptionEnregistree) {
        public BigDecimal resteALivrer() {
            return quantite.subtract(quantiteAcceptee).max(BigDecimal.ZERO);
        }
    }

    public record BonCommande(int id, String numero, LocalDateTime dateCommande, String fournisseur, String produit,
                              String unite, BigDecimal quantite, BigDecimal prixUnitaire, BigDecimal montantTotal,
                              int delaiLivraisonJours, String statut) {
    }

    public enum EtatReception {
        CONFORME, PARTIELLE, NON_CONFORME
    }

    public record Reception(int id, String commande, String produit, String unite, LocalDateTime dateReception,
                            BigDecimal quantiteRecue, BigDecimal quantiteAcceptee, BigDecimal quantiteRefusee,
                            String receptionnaire, String observation, Integer articleRecuId,
                            int articleCommandeId, BigDecimal quantiteCommandee,
                            BigDecimal quantiteAccepteeCumulee, BigDecimal quantiteQuarantaine,
                            BigDecimal quantiteSurplusAcceptee) {
        public Reception(int id, String commande, String produit, String unite, LocalDateTime dateReception,
                         BigDecimal quantiteRecue, BigDecimal quantiteAcceptee, BigDecimal quantiteRefusee,
                         String receptionnaire, String observation, Integer articleRecuId,
                         int articleCommandeId, BigDecimal quantiteCommandee,
                         BigDecimal quantiteAccepteeCumulee) {
            this(id, commande, produit, unite, dateReception, quantiteRecue, quantiteAcceptee,
                    quantiteRefusee, receptionnaire, observation, articleRecuId, articleCommandeId,
                    quantiteCommandee, quantiteAccepteeCumulee, BigDecimal.ZERO, BigDecimal.ZERO);
        }

        public EtatReception etat() {
            if (articleRecuId == null || articleRecuId != articleCommandeId
                    || quantiteRefusee.signum() > 0 || quantiteQuarantaine.signum() > 0
                    || quantiteAcceptee.compareTo(quantiteRecue) < 0) {
                return EtatReception.NON_CONFORME;
            }
            return quantiteAccepteeCumulee.compareTo(quantiteCommandee) < 0
                    ? EtatReception.PARTIELLE : EtatReception.CONFORME;
        }
    }

    public enum StatutPaiement {
        HISTORIQUE, EN_ATTENTE, AUTORISE, PARTIEL, BLOQUE
    }

    public record Facture(int id, String numero, String commande, String produit,
                          Integer produitId, BigDecimal quantiteFacturee, BigDecimal montant, LocalDate dateFacture,
                          StatutPaiement statutPaiement, BigDecimal quantiteAutorisee, BigDecimal montantAutorise,
                          String motifBlocage, BigDecimal resteALivrer, BigDecimal prixUnitaireCommande,
                          BigDecimal quantiteRetournee) {
        public BigDecimal prixUnitaireFacture() {
            if (quantiteFacturee == null || quantiteFacturee.signum() == 0) {
                return BigDecimal.ZERO;
            }
            return montant.divide(quantiteFacturee, 2, RoundingMode.HALF_UP);
        }
    }

    public record BonRetour(int id, String numero, int receptionId, String commande, String fournisseur,
                            String produit, String unite, BigDecimal quantite, String motif,
                            LocalDateTime dateRetour, String magasinier, String statut) {
    }

    public String creer(int propositionId, int createurId) {
        jdbc.sql("""
                INSERT INTO bons_commande (proposition_id, numero, createur_id)
                VALUES (:proposition, :numero, :createur)
                ON CONFLICT (proposition_id) DO NOTHING
                """).param("proposition", propositionId).param("numero", "BC-" + propositionId)
                .param("createur", createurId).update();
        return numeroPourProposition(propositionId).orElseThrow();
    }

    public Optional<String> numeroPourProposition(int propositionId) {
        return jdbc.sql("SELECT numero FROM bons_commande WHERE proposition_id = :id")
                .param("id", propositionId).query(String.class).optional();
    }

    public List<Commande> listerCommandes() {
        return jdbc.sql(COMMANDES + """
                WHERE p.statut = 'APPROUVEE'
                  AND c.statut IN ('EN_ATTENTE_RECEPTION', 'RECEPTION_PARTIELLE')
                  AND p.quantite > COALESCE(r.quantite_acceptee, 0)
                ORDER BY c.date_commande DESC, c.id DESC
                """).query(Commande.class).list();
    }

    public List<Commande> listerCommandesPourFacture() {
        return jdbc.sql(COMMANDES + """
                WHERE p.statut = 'APPROUVEE'
                  AND c.statut IN ('EN_ATTENTE_RECEPTION', 'RECEPTION_PARTIELLE',
                                   'RECEPTION_COMPLETE', 'PAYEE')
                ORDER BY c.date_commande DESC, c.id DESC
                """).query(Commande.class).list();
    }

    public List<BonCommande> listerBonsCommande() {
        return jdbc.sql(BONS_COMMANDE + " ORDER BY c.date_commande DESC, c.id DESC").query(BonCommande.class).list();
    }

    public BonCommande bonCommande(int id) {
        return jdbc.sql(BONS_COMMANDE + " AND c.id = :id").param("id", id).query(BonCommande.class).optional()
                .orElseThrow(() -> new NoSuchElementException("Bon de commande approuvé introuvable."));
    }

    public boolean receptionConformePourFacturation(int commandeId) {
        return jdbc.sql("""
                SELECT COALESCE(SUM(r.quantite_recue), 0) = p.quantite
                       AND COALESCE(BOOL_AND(r.produit_id IS NOT DISTINCT FROM b.produit_id
                           AND r.quantite_recue = r.quantite_acceptee
                           AND r.quantite_refusee = 0 AND r.quantite_quarantaine = 0
                           AND r.quantite_surplus_acceptee = 0), FALSE)
                FROM bons_commande c
                JOIN propositions_achat p ON p.id = c.proposition_id
                JOIN besoins b ON b.id = p.besoin_id
                LEFT JOIN receptions r ON r.commande_id = c.id
                WHERE c.id = :id AND p.statut = 'APPROUVEE'
                GROUP BY p.quantite
                """).param("id", commandeId).query(Boolean.class).optional().orElse(false);
    }

    public Optional<Integer> factureAutomatiquePourCommande(int commandeId) {
        return jdbc.sql("SELECT id FROM factures WHERE commande_id = :id AND pdf IS NOT NULL")
                .param("id", commandeId).query(Integer.class).optional();
    }

    public record FactureAutomatique(int id, String numero, String commande) {
    }

    public List<FactureAutomatique> facturesAutomatiques() {
        return jdbc.sql("""
                SELECT id, numero, details_commande ->> 'numero' AS commande
                FROM factures WHERE pdf IS NOT NULL ORDER BY id DESC
                """).query(FactureAutomatique.class).list();
    }

    public byte[] facturePdf(int id) {
        return jdbc.sql("SELECT pdf FROM factures WHERE id = :id AND pdf IS NOT NULL")
                .param("id", id).query(byte[].class).optional()
                .orElseThrow(() -> new NoSuchElementException("PDF de facture introuvable."));
    }

    public int creerFactureAutomatique(BonCommande bon, int produitId, int utilisateurId,
                                       String numero, LocalDate date, byte[] pdf) {
        return jdbc.sql("""
                INSERT INTO factures (commande_id, produit_id, utilisateur_id, numero, date_facture,
                                      quantite_facturee, montant, details_commande, pdf)
                VALUES (:commande, :produit, :utilisateur, :numero, :date, :quantite, :montant,
                        jsonb_build_object('numero', CAST(:bonNumero AS text),
                            'date_commande', CAST(:dateCommande AS timestamp),
                            'fournisseur', CAST(:fournisseur AS text), 'produit', CAST(:libelle AS text),
                            'unite', CAST(:unite AS text), 'quantite', CAST(:quantite AS numeric),
                            'prix_unitaire', CAST(:prix AS numeric), 'montant_total', CAST(:montant AS numeric)), :pdf)
                RETURNING id
                """).param("commande", bon.id()).param("produit", produitId).param("utilisateur", utilisateurId)
                .param("numero", numero).param("date", date).param("quantite", bon.quantite())
                .param("montant", bon.montantTotal()).param("bonNumero", bon.numero())
                .param("dateCommande", bon.dateCommande()).param("fournisseur", bon.fournisseur())
                .param("libelle", bon.produit()).param("unite", bon.unite()).param("prix", bon.prixUnitaire())
                .param("pdf", pdf).query(Integer.class).single();
    }

    public Commande commande(int id) {
        return jdbc.sql(COMMANDES + " WHERE c.id = :id").param("id", id).query(Commande.class).optional()
                .orElseThrow(() -> new NoSuchElementException("Bon de commande introuvable."));
    }

    public Commande verrouillerCommande(int id) {
        jdbc.sql("SELECT id FROM bons_commande WHERE id = :id FOR UPDATE")
                .param("id", id).query(Integer.class).optional()
                .orElseThrow(() -> new NoSuchElementException("Bon de commande introuvable."));
        return commande(id);
    }

    public void marquerReception(Commande commande) {
        String statut = "EN_ATTENTE_RECEPTION";
        if (commande.resteALivrer().signum() == 0) {
            statut = "RECEPTION_COMPLETE";
        } else if (commande.quantiteAcceptee().signum() > 0) {
            statut = "RECEPTION_PARTIELLE";
        }
        jdbc.sql("""
                UPDATE bons_commande SET statut = :statut
                WHERE id = :id AND statut <> 'PAYEE'
                """).param("statut", statut).param("id", commande.id()).update();
    }

    public List<Reception> listerReceptions() {
        return jdbc.sql("""
                SELECT r.id, c.numero AS commande, COALESCE(pr.nom, r.article_hors_catalogue) AS produit,
                       pr.unite, r.date_reception,
                       r.quantite_recue, r.quantite_acceptee, r.quantite_refusee, u.nom AS receptionnaire,
                       r.observation, r.produit_id AS article_recu_id, b.produit_id AS article_commande_id,
                       pa.quantite AS quantite_commandee,
                       COALESCE((
                           SELECT SUM(r2.quantite_acceptee)
                           FROM receptions r2
                           WHERE r2.commande_id = c.id AND r2.produit_id = b.produit_id
                       ), 0) AS quantite_acceptee_cumulee,
                       r.quantite_quarantaine, r.quantite_surplus_acceptee
                FROM receptions r
                JOIN bons_commande c ON c.id = r.commande_id
                JOIN propositions_achat pa ON pa.id = c.proposition_id
                JOIN besoins b ON b.id = pa.besoin_id
                LEFT JOIN produits pr ON pr.id = r.produit_id
                JOIN utilisateurs u ON u.id = r.receptionnaire_id
                ORDER BY r.date_reception DESC, r.id DESC
                """).query(Reception.class).list();
    }

    public List<BonRetour> listerBonsRetour() {
        return jdbc.sql("""
                SELECT br.id, br.numero, br.reception_id, c.numero AS commande,
                       f.nom AS fournisseur,
                       COALESCE(pr.nom, r.article_hors_catalogue) AS produit,
                       pr.unite, br.quantite, br.motif, br.date_retour, u.nom AS magasinier, br.statut
                FROM bons_retour br
                JOIN receptions r ON r.id = br.reception_id
                JOIN bons_commande c ON c.id = r.commande_id
                JOIN propositions_achat pa ON pa.id = c.proposition_id
                JOIN offres_fournisseurs o ON o.id = pa.offre_id
                JOIN fournisseurs f ON f.id = o.fournisseur_id
                LEFT JOIN produits pr ON pr.id = r.produit_id
                JOIN utilisateurs u ON u.id = br.utilisateur_id
                ORDER BY br.date_retour DESC, br.id DESC
                """).query(BonRetour.class).list();
    }

    public Optional<String> creerBonRetourDepuisReception(int receptionId, int utilisateurId) {
        jdbc.sql("""
                INSERT INTO bons_retour (reception_id, numero, quantite, motif, utilisateur_id)
                SELECT r.id, 'BRT-' || r.id, r.quantite_refusee, r.observation, :utilisateur
                FROM receptions r
                WHERE r.id = :reception AND r.quantite_refusee > 0
                ON CONFLICT (reception_id) DO NOTHING
                """).param("reception", receptionId).param("utilisateur", utilisateurId).update();

        return jdbc.sql("SELECT numero FROM bons_retour WHERE reception_id = :reception")
                .param("reception", receptionId).query(String.class).optional();
    }

    public Optional<Integer> receptionPourJeton(UUID jeton) {
        return jdbc.sql("SELECT id FROM receptions WHERE jeton_saisie = :jeton")
                .param("jeton", jeton).query(Integer.class).optional();
    }

    public boolean receptionDejaSaisie(UUID jeton) {
        return jdbc.sql("SELECT 1 FROM receptions WHERE jeton_saisie = :jeton")
                .param("jeton", jeton).query(Integer.class).optional().isPresent();
    }

    public void enregistrerReception(int commandeId, Integer produitId, String articleHorsCatalogue,
                                     int receptionnaireId, BigDecimal recue, BigDecimal acceptee,
                                     BigDecimal quarantaine, BigDecimal surplusAcceptee,
                                     String observation, UUID jeton) {
        BigDecimal refusee = recue.subtract(acceptee).subtract(quarantaine);
        jdbc.sql("""
                INSERT INTO receptions (commande_id, produit_id, article_hors_catalogue, receptionnaire_id, quantite_recue,
                                        quantite_acceptee, quantite_refusee, quantite_quarantaine,
                                        quantite_surplus_acceptee, observation, jeton_saisie)
                VALUES (:commande, :produit, :article, :utilisateur, :recue, :acceptee, :refusee,
                        :quarantaine, :surplus, :observation, :jeton)
                ON CONFLICT (jeton_saisie) DO NOTHING
                """).param("commande", commandeId).param("produit", produitId).param("article", articleHorsCatalogue)
                .param("utilisateur", receptionnaireId)
                .param("recue", recue).param("acceptee", acceptee).param("refusee", refusee)
                .param("quarantaine", quarantaine).param("surplus", surplusAcceptee)
                .param("observation", observation).param("jeton", jeton).update();
    }

    public List<Facture> listerFactures() {
        return jdbc.sql(FACTURES + " ORDER BY f.date_enregistrement DESC, f.id DESC").query(Facture.class).list();
    }

    public List<Facture> facturesPourRapprochement(int commandeId) {
        // La date de saisie ne change pas quand une facture est antidatée.
        return jdbc.sql(FACTURES + " WHERE f.commande_id = :id ORDER BY f.id")
                .param("id", commandeId).query(Facture.class).list();
    }

    public boolean enregistrerFacture(int commandeId, Integer produitId, String articleHorsCatalogue,
                                      int utilisateurId, String numero, LocalDate date, BigDecimal quantite,
                                      BigDecimal montant) {
        return jdbc.sql("""
                INSERT INTO factures (commande_id, produit_id, article_hors_catalogue, utilisateur_id, numero, date_facture,
                                      quantite_facturee, montant)
                VALUES (:commande, :produit, :article, :utilisateur, :numero, :date, :quantite, :montant)
                ON CONFLICT (commande_id, numero) DO NOTHING
                """).param("commande", commandeId).param("produit", produitId).param("article", articleHorsCatalogue)
                .param("utilisateur", utilisateurId)
                .param("numero", numero).param("date", date).param("quantite", quantite).param("montant", montant)
                .update() == 1;
    }

    public void enregistrerRapprochement(int id, StatutPaiement statut, BigDecimal quantite,
                                         BigDecimal montant, String motif) {
        jdbc.sql("""
                UPDATE factures SET statut_paiement = :statut, quantite_autorisee = :quantite,
                                    montant_autorise = :montant, motif_blocage = :motif
                WHERE id = :id
                """).param("statut", statut.name()).param("quantite", quantite).param("montant", montant)
                .param("motif", motif).param("id", id).update();
    }
}
