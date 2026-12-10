-- Sprint 4 : confirmation de réception, surplus et quarantaine.
BEGIN;

ALTER TABLE receptions
    ADD COLUMN IF NOT EXISTS quantite_quarantaine NUMERIC(12,3) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS quantite_surplus_acceptee NUMERIC(12,3) NOT NULL DEFAULT 0;

ALTER TABLE receptions
    ADD CONSTRAINT receptions_quantite_quarantaine_check CHECK (quantite_quarantaine >= 0),
    ADD CONSTRAINT receptions_quantite_surplus_check CHECK (quantite_surplus_acceptee >= 0);

DO $$
DECLARE
    constraint_name TEXT;
BEGIN
    SELECT c.conname INTO constraint_name
    FROM pg_constraint c
    WHERE c.conrelid = 'receptions'::regclass
      AND c.contype = 'c'
      AND pg_get_constraintdef(c.oid) LIKE '%quantite_recue%quantite_acceptee%quantite_refusee%'
    LIMIT 1;

    IF constraint_name IS NOT NULL THEN
        EXECUTE 'ALTER TABLE receptions DROP CONSTRAINT ' || quote_ident(constraint_name);
    END IF;
END $$;

ALTER TABLE receptions
    ADD CONSTRAINT receptions_quantite_total_check
    CHECK (quantite_recue = quantite_acceptee + quantite_refusee + quantite_quarantaine);

CREATE TABLE IF NOT EXISTS stocks_quarantaine (
    produit_id INTEGER PRIMARY KEY REFERENCES produits(id),
    quantite_stock NUMERIC(12,3) NOT NULL DEFAULT 0 CHECK (quantite_stock >= 0)
);

COMMIT;
