package com.itu.achat_vente_stock.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class StockRepository {

    private final JdbcClient jdbc;

    public StockRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record SituationBesoin(int id, String produit, String unite, String demandeur,
                                  String departement, LocalDate dateSouhaitee, String motif,
                                  BigDecimal demandee, BigDecimal distribuee, BigDecimal stock) {

        public BigDecimal restante() {
            return demandee.subtract(distribuee).max(BigDecimal.ZERO);
        }

        public BigDecimal distribuable() {
            return restante().min(stock);
        }

        public BigDecimal manquante() {
            return restante().subtract(distribuable());
        }
    }

    public List<SituationBesoin> besoinsApprouves() {
        return jdbc.sql("""
                SELECT b.id, p.nom AS produit, p.unite, u.nom AS demandeur, dep.nom AS departement,
                       b.date_souhaitee, b.motif_demande AS motif, b.quantite AS demandee,
                       COALESCE(d.total, 0) AS distribuee, COALESCE(s.quantite_stock, 0) AS stock
                FROM besoins b
                JOIN produits p ON p.id = b.produit_id
                JOIN utilisateurs u ON u.id = b.demandeur_id
                JOIN departements dep ON dep.id = b.departement_id
                LEFT JOIN stocks s ON s.produit_id = p.id
                LEFT JOIN LATERAL (
                    SELECT SUM(quantite) AS total FROM distributions WHERE besoin_id = b.id
                ) d ON TRUE
                WHERE b.statut = 'APPROUVE'
                ORDER BY b.date_souhaitee, b.date_creation, b.id
                """).query(SituationBesoin.class).list();
    }

    public BigDecimal quantiteDistribuee(int besoinId) {
        return jdbc.sql("SELECT COALESCE(SUM(quantite), 0) FROM distributions WHERE besoin_id = :besoinId")
                .param("besoinId", besoinId).query(BigDecimal.class).single();
    }

    public boolean debiter(int produitId, BigDecimal quantite) {
        return jdbc.sql("""
                UPDATE stocks SET quantite_stock = quantite_stock - :quantite
                WHERE produit_id = :produitId AND quantite_stock >= :quantite
                """).param("produitId", produitId).param("quantite", quantite).update() == 1;
    }

    public void enregistrerDistribution(int besoinId, int utilisateurId, BigDecimal quantite) {
        jdbc.sql("""
                INSERT INTO distributions (besoin_id, utilisateur_id, quantite)
                VALUES (:besoinId, :utilisateurId, :quantite)
                """).param("besoinId", besoinId).param("utilisateurId", utilisateurId)
                .param("quantite", quantite).update();
    }

    public void crediter(int produitId, BigDecimal quantite) {
        jdbc.sql("""
                INSERT INTO stocks (produit_id, quantite_stock)
                VALUES (:produitId, :quantite)
                ON CONFLICT (produit_id) DO UPDATE
                SET quantite_stock = stocks.quantite_stock + EXCLUDED.quantite_stock
                """).param("produitId", produitId).param("quantite", quantite).update();
    }

    public void mettreEnQuarantaine(int produitId, BigDecimal quantite) {
        jdbc.sql("""
                INSERT INTO stocks_quarantaine (produit_id, quantite_stock)
                VALUES (:produitId, :quantite)
                ON CONFLICT (produit_id) DO UPDATE
                SET quantite_stock = stocks_quarantaine.quantite_stock + EXCLUDED.quantite_stock
                """).param("produitId", produitId).param("quantite", quantite).update();
    }
}
