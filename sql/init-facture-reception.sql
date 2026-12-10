-- À exécuter après init-suivi-achats.sql et init-confirmation-reception.sql.
BEGIN;

ALTER TABLE factures
    ADD COLUMN details_commande JSONB,
    ADD COLUMN pdf BYTEA,
    ADD CONSTRAINT factures_document_check CHECK ((details_commande IS NULL) = (pdf IS NULL));

CREATE UNIQUE INDEX factures_document_commande_idx ON factures (commande_id) WHERE pdf IS NOT NULL;

COMMIT;
