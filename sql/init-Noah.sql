INSERT INTO departements (nom) VALUES
    ('IT'),
    ('Finance'),
    ('Direction générale'),
    ('Achats'),
    ('Logistique');

INSERT INTO roles (nom) VALUES
    ('EMPLOYE'),
    ('CHEF_DEPARTEMENT'),
    ('DIRECTEUR_GENERAL'),
    ('DIRECTEUR_FINANCIER'),
    ('ACHETEUR'),
    ('MAGASINIER');

    CREATE EXTENSION IF NOT EXISTS pgcrypto;

INSERT INTO utilisateurs
    (nom, email, mot_de_passe_hash, departement_id, role_id)
SELECT
    v.nom,
    v.email,
    crypt('test', gen_salt('bf', 12)),
    d.id,
    r.id
FROM (
    VALUES
        ('Jean',  'jean@test.com',  'IT', 'EMPLOYE'),
        ('Paul',  'paul@test.com',  'IT', 'CHEF_DEPARTEMENT'),
        ('Kevin', 'kevin@test.com', 'IT', 'EMPLOYE'),
        ('Marie', 'marie@test.com', 'Finance', 'EMPLOYE'),
        ('Lucas', 'lucas@test.com', 'Finance', 'CHEF_DEPARTEMENT'),
        ('Sarah', 'sarah@test.com', 'Direction générale', 'DIRECTEUR_GENERAL'),
        ('Nadia', 'nadia@test.com', 'Finance', 'DIRECTEUR_FINANCIER'),
        ('Marc',  'marc@test.com',  'Achats', 'ACHETEUR'),
        ('Julie', 'julie@test.com', 'Logistique', 'MAGASINIER')
) AS v(nom, email, departement, role)
JOIN departements d ON d.nom = v.departement
JOIN roles r ON r.nom = v.role;

INSERT INTO produits (nom, est_matiere_premiere, unite) VALUES
    -- Matériel informatique
    ('Ordinateur portable', FALSE, 'piece'),
    ('Ordinateur de bureau', FALSE, 'piece'),
    ('Souris USB', FALSE, 'piece'),
    ('Clavier', FALSE, 'piece'),
    ('Écran 24 pouces', FALSE, 'piece'),
    ('Imprimante', FALSE, 'piece'),
    ('Disque SSD 512 Go', FALSE, 'piece'),

    -- Fournitures de bureau
    ('Papier A4', FALSE, 'ramette'),
    ('Stylo bleu', FALSE, 'piece'),
    ('Cartouche d''encre', FALSE, 'piece'),
    ('Chaise de bureau', FALSE, 'piece'),
    ('Classeur', FALSE, 'piece'),

    -- Matières premières
    ('Bois', TRUE, 'm3'),
    ('Acier', TRUE, 'kg'),
    ('Aluminium', TRUE, 'kg'),
    ('Plastique', TRUE, 'kg'),
    ('Tissu', TRUE, 'metre'),
    ('Peinture', TRUE, 'litre');
    
INSERT INTO utilisateurs
    (nom, email, mot_de_passe_hash, departement_id, role_id)
SELECT
    v.nom,
    v.email,
    crypt('test', gen_salt('bf', 12)),
    d.id,
    r.id
FROM (
    VALUES
        ('Nadia', 'nadia@test.com', 'Finance', 'DIRECTEUR_FINANCIER')
) AS v(nom, email, departement, role)
JOIN departements d ON d.nom = v.departement
JOIN roles r ON r.nom = v.role;

    INSERT INTO utilisateurs
    (nom, email, mot_de_passe_hash, departement_id, role_id)
SELECT
    v.nom,
    v.email,
    crypt('test', gen_salt('bf', 12)),
    d.id,
    r.id
FROM (
    VALUES
        ('Noah', 'noah@test.com', 'Achats', 'CHEF_DEPARTEMENT')
) AS v(nom, email, departement, role)
JOIN departements d ON d.nom = v.departement
JOIN roles r ON r.nom = v.role;