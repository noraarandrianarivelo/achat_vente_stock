-- Données de démonstration à charger après init-Noah.sql et init-fournisseurs.sql.
-- Pour tester le circuit, créez et faites approuver un besoin portant sur un produit sans stock.
INSERT INTO offres_fournisseurs
    (fournisseur_id, produit_id, prix_unitaire, delai_livraison_jours, delai_paiement_jours, conditions_paiement)
SELECT f.id, p.id, o.prix_unitaire, o.livraison, o.paiement, o.conditions
FROM (VALUES
    ('Ordinateur de bureau', 'Papeterie Analakely', 1790000.00,  9, 30, 'Virement à 30 jours'),
    ('Ordinateur de bureau', 'Bureau Plus',         1850000.00,  2, 15, 'Chèque à 15 jours'),
    ('Ordinateur de bureau', 'Office Mada',         1850000.00,  2, 45, 'Virement à 45 jours'),
    ('Ordinateur de bureau', 'Grossiste Tana',      1720000.00, 14,  0, 'Paiement comptant'),

    ('Ordinateur portable',  'Papeterie Analakely', 2380000.00,  7, 30, 'Virement à 30 jours'),
    ('Ordinateur portable',  'Bureau Plus',         2490000.00,  2, 15, 'Chèque à 15 jours'),
    ('Ordinateur portable',  'Office Mada',         2420000.00,  4, 60, 'Virement à 60 jours'),
    ('Ordinateur portable',  'Grossiste Tana',      2250000.00, 12,  0, 'Paiement comptant'),

    ('Souris USB',           'Papeterie Analakely',   24500.00,  5, 15, 'Virement à 15 jours'),
    ('Souris USB',           'Bureau Plus',           25000.00,  2, 30, 'Virement à 30 jours'),
    ('Souris USB',           'Office Mada',           24000.00,  4, 30, 'Virement à 30 jours'),
    ('Souris USB',           'Grossiste Tana',        22000.00, 10,  0, 'Paiement comptant')
) AS o(produit, fournisseur, prix_unitaire, livraison, paiement, conditions)
JOIN produits p ON p.nom = o.produit
JOIN fournisseurs f ON f.nom = o.fournisseur
ON CONFLICT (fournisseur_id, produit_id) DO NOTHING;
