-- 1) Un fournisseur se désactive, il ne se supprime pas
ALTER TABLE fournisseurs
    ADD COLUMN actif BOOLEAN NOT NULL DEFAULT TRUE;

-- 2) Paramètres de comparaison (une seule ligne, id = 1)
CREATE TABLE parametres_comparaison (
    id INTEGER PRIMARY KEY DEFAULT 1 CHECK (id = 1),
    seuil_ecart_prix_pct NUMERIC(5,2) NOT NULL DEFAULT 5
        CHECK (seuil_ecart_prix_pct >= 0),
    seuil_ecart_livraison_jours INTEGER NOT NULL DEFAULT 2
        CHECK (seuil_ecart_livraison_jours >= 0),
    seuil_ecart_paiement_jours INTEGER NOT NULL DEFAULT 5
        CHECK (seuil_ecart_paiement_jours >= 0),
    nb_min_fournisseurs INTEGER NOT NULL DEFAULT 3
        CHECK (nb_min_fournisseurs >= 1)
);
INSERT INTO parametres_comparaison (id) VALUES (1);

-- 3) Données de test
INSERT INTO fournisseurs (nom, telephone, email, adresse) VALUES
    ('Papeterie Analakely', '034 11 111 11', 'contact@analakely.mg', 'Analakely, Antananarivo'),
    ('Bureau Plus',         '034 22 222 22', 'vente@bureauplus.mg',  'Ankorondrano, Antananarivo'),
    ('Office Mada',         '034 33 333 33', 'info@officemada.mg',   'Ivandry, Antananarivo'),
    ('Grossiste Tana',      '034 44 444 44', 'achat@grossiste.mg',   'Andravoahangy, Antananarivo');

INSERT INTO offres_fournisseurs
    (fournisseur_id, produit_id, prix_unitaire, delai_livraison_jours, delai_paiement_jours, conditions_paiement)
SELECT f.id, p.id, o.pu, o.livraison, o.paiement, o.conditions
FROM (VALUES
    ('Papeterie Analakely', 'Papier A4',  10000.00,  7, 30, 'Virement à 30 jours'),
    ('Bureau Plus',         'Papier A4',  10200.00,  3, 15, 'Chèque à 15 jours'),
    ('Office Mada',         'Papier A4',  10100.00,  3, 45, 'Virement à 45 jours'),
    ('Grossiste Tana',      'Papier A4',   9500.00, 20,  0, 'Paiement comptant'),
    ('Papeterie Analakely', 'Bois',      300000.00,  5, 30, 'Virement à 30 jours'),
    ('Office Mada',         'Bois',      305000.00,  5, 60, 'Virement à 60 jours'),
    ('Grossiste Tana',      'Bois',      280000.00, 10, 15, 'Chèque à 15 jours'),
    ('Bureau Plus',         'Souris USB', 25000.00,  2, 30, 'Virement à 30 jours'),
    ('Office Mada',         'Souris USB', 24000.00,  4, 30, 'Virement à 30 jours')
) AS o(fournisseur, produit, pu, livraison, paiement, conditions)
JOIN fournisseurs f ON f.nom = o.fournisseur
JOIN produits     p ON p.nom = o.produit;

-- 4) [PARTAGÉ avec la Personne 4] La proposition garde une copie des conditions choisies
ALTER TABLE propositions_achat
    ADD COLUMN quantite NUMERIC(12,3) NOT NULL CHECK (quantite > 0),
    ADD COLUMN prix_unitaire NUMERIC(14,2) NOT NULL CHECK (prix_unitaire > 0),
    ADD COLUMN montant_total NUMERIC(16,2) NOT NULL CHECK (montant_total > 0),
    ADD COLUMN delai_livraison_jours INTEGER NOT NULL CHECK (delai_livraison_jours >= 0),
    ADD COLUMN delai_paiement_jours INTEGER NOT NULL CHECK (delai_paiement_jours >= 0);