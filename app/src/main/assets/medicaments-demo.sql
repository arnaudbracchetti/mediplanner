-- Base médicaments de démonstration (ticket #17), en attendant le jeu construit depuis l'open data ANSM (ADR 0003).
-- Tables et colonnes reprennent les noms ANSM. Les codes CIS, groupes et CIP13 sont fictifs.
-- Les colonnes « recherche » sont remplies à l'installation avec la fonction normaliser de :core.

CREATE TABLE specialite (
    cis TEXT PRIMARY KEY,
    denomination TEXT NOT NULL,
    recherche TEXT
);

CREATE TABLE composant (
    cis TEXT NOT NULL REFERENCES specialite(cis),
    substance TEXT NOT NULL,
    nature TEXT NOT NULL,
    recherche TEXT
);

CREATE TABLE groupe_generique (
    code_groupe TEXT PRIMARY KEY,
    libelle TEXT NOT NULL
);

CREATE TABLE specialite_groupe_generique (
    code_groupe TEXT NOT NULL REFERENCES groupe_generique(code_groupe),
    cis TEXT NOT NULL REFERENCES specialite(cis),
    role TEXT NOT NULL
);

-- unites : total d'unités de la boîte, déjà calculé (nombre × quantité du récipient ANSM), null si inconnu.
CREATE TABLE presentation (
    cip TEXT PRIMARY KEY,
    cis TEXT NOT NULL REFERENCES specialite(cis),
    denomination TEXT NOT NULL,
    unites INTEGER
);

CREATE INDEX composant_cis ON composant(cis);
CREATE INDEX specialite_groupe_cis ON specialite_groupe_generique(cis);

INSERT INTO specialite (cis, denomination) VALUES
    ('69000001', 'TRIATEC 5 mg, comprimé sécable'),
    ('69000002', 'TRIATEC 2,5 mg, comprimé sécable'),
    ('69000003', 'RAMIPRIL BIOGARAN 5 mg, comprimé sécable'),
    ('69000004', 'RAMIPRIL ARROW 2,5 mg, comprimé sécable'),
    ('69000005', 'KARDEGIC 75 mg, poudre pour solution buvable en sachet-dose'),
    ('69000006', 'ACETYLSALICYLATE DE LYSINE BIOGARAN 75 mg, poudre pour solution buvable en sachet-dose'),
    ('69000007', 'LEVOTHYROX 75 microgrammes, comprimé sécable'),
    ('69000008', 'LEVOTHYROX 100 microgrammes, comprimé sécable');

INSERT INTO composant (cis, substance, nature) VALUES
    ('69000001', 'ramipril', 'Substance active'),
    ('69000002', 'ramipril', 'Substance active'),
    ('69000003', 'ramipril', 'Substance active'),
    ('69000004', 'ramipril', 'Substance active'),
    ('69000005', 'acétylsalicylate de lysine', 'Substance active'),
    ('69000005', 'acide acétylsalicylique', 'Fraction active'),
    ('69000006', 'acétylsalicylate de lysine', 'Substance active'),
    ('69000006', 'acide acétylsalicylique', 'Fraction active'),
    ('69000007', 'lévothyroxine sodique', 'Substance active'),
    ('69000008', 'lévothyroxine sodique', 'Substance active');

INSERT INTO groupe_generique (code_groupe, libelle) VALUES
    ('9001', 'RAMIPRIL 5 mg - TRIATEC 5 mg, comprimé sécable'),
    ('9002', 'RAMIPRIL 2,5 mg - TRIATEC 2,5 mg, comprimé sécable'),
    ('9003', 'ACIDE ACETYLSALICYLIQUE 75 mg - KARDEGIC 75 mg, poudre pour solution buvable en sachet-dose');

INSERT INTO specialite_groupe_generique (code_groupe, cis, role) VALUES
    ('9001', '69000001', 'REFERENCE'),
    ('9001', '69000003', 'GENERIQUE'),
    ('9002', '69000002', 'REFERENCE'),
    ('9002', '69000004', 'GENERIQUE'),
    ('9003', '69000005', 'REFERENCE'),
    ('9003', '69000006', 'GENERIQUE');

INSERT INTO presentation (cip, cis, denomination, unites) VALUES
    ('3400930000014', '69000001', 'plaquette(s) PVC aluminium de 30 comprimé(s)', 30),
    ('3400930000021', '69000002', 'plaquette(s) PVC aluminium de 30 comprimé(s)', 30),
    ('3400930000038', '69000003', 'plaquette(s) PVC aluminium de 90 comprimé(s)', 90),
    ('3400930000045', '69000004', 'plaquette(s) PVC aluminium de 30 comprimé(s)', 30),
    ('3400930000052', '69000005', '30 sachet(s)-dose(s) papier aluminium', 30),
    ('3400930000069', '69000006', '30 sachet(s)-dose(s) papier aluminium', 30),
    ('3400930000076', '69000007', 'plaquette(s) PVC aluminium de 30 comprimé(s)', 30),
    ('3400930000083', '69000008', 'plaquette(s) PVC aluminium de 30 comprimé(s)', NULL);
