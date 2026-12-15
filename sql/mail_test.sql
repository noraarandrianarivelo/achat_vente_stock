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
        ('Noah',  'noahandriamanana41@gmail.com',  'IT', 'CHEF_DEPARTEMENT')
) AS v(nom, email, departement, role)
JOIN departements d ON d.nom = v.departement
JOIN roles r ON r.nom = v.role;
