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
        ('Marc',  'marc@test.com',  'Achats', 'ACHETEUR'),
        ('Julie', 'julie@test.com', 'Logistique', 'MAGASINIER')
) AS v(nom, email, departement, role)
JOIN departements d ON d.nom = v.departement
JOIN roles r ON r.nom = v.role;