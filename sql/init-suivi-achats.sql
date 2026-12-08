-- À exécuter après init-fournisseurs.sql.
BEGIN;

INSERT INTO roles (nom) VALUES ('DIRECTEUR_FINANCIER') ON CONFLICT (nom) DO NOTHING;

ALTER TABLE propositions_achat
    ADD COLUMN decision_financiere VARCHAR(10) CHECK (decision_financiere IN ('ACCEPTEE', 'REFUSEE')),
    ADD COLUMN motif_financier VARCHAR(1000),
    ADD COLUMN conditions_paiement TEXT;

UPDATE propositions_achat p
SET conditions_paiement = o.conditions_paiement
FROM offres_fournisseurs o
WHERE o.id = p.offre_id;

UPDATE propositions_achat
SET decision_financiere = CASE statut WHEN 'REFUSEE_FINANCE' THEN 'REFUSEE' ELSE 'ACCEPTEE' END,
    motif_financier = CASE WHEN statut = 'REFUSEE_FINANCE' THEN LEFT(motif_refus, 1000) END
WHERE validateur_financier_id IS NOT NULL AND statut IN ('APPROUVEE', 'REFUSEE_FINANCE');

-- Dans l'ancien circuit, une validation DG laissait la proposition « A_VALIDER ».
UPDATE propositions_achat
SET statut = 'APPROUVEE'
WHERE statut = 'A_VALIDER' AND validateur_direction_id IS NOT NULL;

INSERT INTO bons_commande (proposition_id, numero, createur_id, date_commande)
SELECT id, 'BC-' || id, validateur_direction_id, COALESCE(date_validation_direction, date_creation)
FROM propositions_achat
WHERE statut = 'APPROUVEE' AND validateur_direction_id IS NOT NULL
ON CONFLICT (proposition_id) DO NOTHING;

ALTER TABLE receptions
    ADD COLUMN produit_id INTEGER REFERENCES produits(id),
    ADD COLUMN article_hors_catalogue VARCHAR(150),
    ADD COLUMN jeton_saisie UUID UNIQUE;

UPDATE receptions r
SET produit_id = b.produit_id
FROM bons_commande c
JOIN propositions_achat p ON p.id = c.proposition_id
JOIN besoins b ON b.id = p.besoin_id
WHERE c.id = r.commande_id;

ALTER TABLE receptions ADD CHECK ((produit_id IS NOT NULL) <> (article_hors_catalogue IS NOT NULL));
CREATE INDEX receptions_commande_idx ON receptions (commande_id);

ALTER TABLE factures
    DROP CONSTRAINT factures_commande_id_key,
    ADD CONSTRAINT factures_commande_numero_key UNIQUE (commande_id, numero),
    ALTER COLUMN montant TYPE NUMERIC(16,2),
    ADD COLUMN produit_id INTEGER REFERENCES produits(id),
    ADD COLUMN article_hors_catalogue VARCHAR(150),
    ADD COLUMN quantite_facturee NUMERIC(12,3) CHECK (quantite_facturee > 0),
    ADD COLUMN statut_paiement VARCHAR(20) NOT NULL DEFAULT 'HISTORIQUE'
        CHECK (statut_paiement IN ('HISTORIQUE', 'EN_ATTENTE', 'AUTORISE', 'PARTIEL', 'BLOQUE')),
    ADD COLUMN quantite_autorisee NUMERIC(12,3) NOT NULL DEFAULT 0 CHECK (quantite_autorisee >= 0),
    ADD COLUMN montant_autorise NUMERIC(16,2) NOT NULL DEFAULT 0 CHECK (montant_autorise >= 0),
    ADD COLUMN motif_blocage TEXT,
    ADD CHECK (quantite_autorisee <= quantite_facturee AND montant_autorise <= montant),
    ADD CHECK (statut_paiement = 'HISTORIQUE' OR
               (quantite_facturee IS NOT NULL AND (produit_id IS NOT NULL) <> (article_hors_catalogue IS NOT NULL)));

ALTER TABLE factures ALTER COLUMN statut_paiement SET DEFAULT 'EN_ATTENTE';

COMMIT;
