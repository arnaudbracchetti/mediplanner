-- Base médicaments de démonstration (ticket #17), en attendant le jeu construit depuis l'open data ANSM (ADR 0003).
-- Tables et colonnes reprennent les noms ANSM. Les codes CIS, groupes et CIP13 sont fictifs, sauf le pantoprazole 20 mg en fin de fichier.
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

-- Pantoprazole 20 mg : vraies données de la base publique des médicaments (groupe générique 711), pour tester le scan
-- d'une vraie boîte. Rôle REFERENCE pour le type 0 (princeps) du fichier ANSM. Unités : nombre de récipients × comprimés.

INSERT INTO specialite (cis, denomination) VALUES
    ('60065294', 'PANTOPRAZOLE ZF 20 mg, comprimé gastro-résistant'),
    ('60670457', 'PANTOPRAZOLE ZENTIVA 20 mg, comprimé gastro-résistant'),
    ('60789970', 'PANTOPRAZOLE CRISTERS 20 mg, comprimé gastro-résistant'),
    ('60905873', 'PANTOPRAZOLE EG 20 mg, comprimé gastro-résistant'),
    ('62257471', 'PANTOPRAZOLE SANDOZ 20 mg, comprimé gastro-résistant'),
    ('63873893', 'PANTOPRAZOLE ALMUS 20 mg, comprimé gastro-résistant'),
    ('63896963', 'PANTOPRAZOLE TEVA SANTE 20 mg, comprimé gastro-résistant'),
    ('63973299', 'PANTOPRAZOLE TEVA CONSEIL 20 mg, comprimé gastro-résistant'),
    ('64033881', 'PANTOPRAZOLE KRKA 20 mg, comprimé gastro-résistant'),
    ('64121178', 'PANTOPRAZOLE ZYDUS FRANCE 20 mg, comprimé gastro-résistant'),
    ('64544018', 'PANTOPRAZOLE VIATRIS 20 mg, comprimé gastro-résistant'),
    ('64895526', 'PANTOPRAZOLE VIATRIS SANTE 20 mg, comprimé gastro-résistant'),
    ('65109848', 'PANTOPRAZOLE BIOGARAN 20 mg, comprimé gastro-résistant'),
    ('65220275', 'INIPOMP 20 mg, comprimé gastro-résistant'),
    ('65410328', 'PANTOPRAZOLE VIATRIS GENERIQUES 20 mg, comprimé gastro-résistant'),
    ('65479580', 'PANTOPRAZOLE EG LABO Conseil 20 mg, comprimé gastro-résistant'),
    ('66187344', 'PANTOPRAZOLE CRISTERS PHARMA 20 mg, comprimé gastro-résistant'),
    ('66350332', 'PANTOPRAZOLE VIATRIS CONSEIL 20 mg, comprimé gastro-résistant'),
    ('66870977', 'PANTOPRAZOLE ARROW CONSEIL 20 mg, comprimé gastro-résistant'),
    ('67232155', 'EUPANTOL 20 mg, comprimé gastro-résistant'),
    ('67471874', 'PANTOPRAZOLE EVOLUGEN 20 mg, comprimé gastro-résistant'),
    ('67655664', 'PANTOPRAZOLE ARROW GENERIQUES 20 mg, comprimé gastro-résistant'),
    ('67719654', 'PANTOPRAZOLE SANDOZ CONSEIL 20 mg, comprimé gastro-résistant'),
    ('69424492', 'IPRAALOX 20 mg, comprimé gastro-résistant');

INSERT INTO composant (cis, substance, nature) VALUES
    ('60065294', 'pantoprazole', 'Fraction thérapeutique'),
    ('60065294', 'pantoprazole sodique sesquihydraté', 'Substance active'),
    ('60670457', 'pantoprazole', 'Fraction thérapeutique'),
    ('60670457', 'pantoprazole sodique sesquihydraté', 'Substance active'),
    ('60789970', 'pantoprazole', 'Fraction thérapeutique'),
    ('60789970', 'pantoprazole sodique sesquihydraté', 'Substance active'),
    ('60905873', 'pantoprazole', 'Fraction thérapeutique'),
    ('60905873', 'pantoprazole sodique sesquihydraté', 'Substance active'),
    ('62257471', 'pantoprazole', 'Fraction thérapeutique'),
    ('62257471', 'pantoprazole sodique sesquihydraté', 'Substance active'),
    ('63873893', 'pantoprazole', 'Fraction thérapeutique'),
    ('63873893', 'pantoprazole sodique sesquihydraté', 'Substance active'),
    ('63896963', 'pantoprazole', 'Fraction thérapeutique'),
    ('63896963', 'pantoprazole sodique sesquihydraté', 'Substance active'),
    ('63973299', 'pantoprazole', 'Fraction thérapeutique'),
    ('63973299', 'pantoprazole sodique sesquihydraté', 'Substance active'),
    ('64033881', 'pantoprazole', 'Fraction thérapeutique'),
    ('64033881', 'pantoprazole sodique sesquihydraté', 'Substance active'),
    ('64121178', 'pantoprazole', 'Fraction thérapeutique'),
    ('64121178', 'pantoprazole sodique sesquihydraté', 'Substance active'),
    ('64544018', 'pantoprazole', 'Fraction thérapeutique'),
    ('64544018', 'pantoprazole sodique sesquihydraté', 'Substance active'),
    ('64895526', 'pantoprazole', 'Fraction thérapeutique'),
    ('64895526', 'pantoprazole sodique sesquihydraté', 'Substance active'),
    ('65109848', 'pantoprazole', 'Fraction thérapeutique'),
    ('65109848', 'pantoprazole sodique sesquihydraté', 'Substance active'),
    ('65220275', 'pantoprazole', 'Fraction thérapeutique'),
    ('65220275', 'pantoprazole sodique sesquihydraté', 'Substance active'),
    ('65410328', 'pantoprazole', 'Fraction thérapeutique'),
    ('65410328', 'pantoprazole sodique sesquihydraté', 'Substance active'),
    ('65479580', 'pantoprazole', 'Fraction thérapeutique'),
    ('65479580', 'pantoprazole sodique sesquihydraté', 'Substance active'),
    ('66187344', 'pantoprazole', 'Fraction thérapeutique'),
    ('66187344', 'pantoprazole sodique sesquihydraté', 'Substance active'),
    ('66350332', 'pantoprazole', 'Fraction thérapeutique'),
    ('66350332', 'pantoprazole sodique sesquihydraté', 'Substance active'),
    ('66870977', 'pantoprazole', 'Fraction thérapeutique'),
    ('66870977', 'pantoprazole sodique sesquihydraté', 'Substance active'),
    ('67232155', 'pantoprazole', 'Fraction thérapeutique'),
    ('67232155', 'pantoprazole sodique sesquihydraté', 'Substance active'),
    ('67471874', 'pantoprazole', 'Fraction thérapeutique'),
    ('67471874', 'pantoprazole sodique sesquihydraté', 'Substance active'),
    ('67655664', 'pantoprazole', 'Fraction thérapeutique'),
    ('67655664', 'pantoprazole sodique sesquihydraté', 'Substance active'),
    ('67719654', 'pantoprazole', 'Fraction thérapeutique'),
    ('67719654', 'pantoprazole sodique sesquihydraté', 'Substance active'),
    ('69424492', 'pantoprazole', 'Fraction thérapeutique'),
    ('69424492', 'pantoprazole sodique sesquihydraté', 'Substance active');

INSERT INTO groupe_generique (code_groupe, libelle) VALUES
    ('711', 'PANTOPRAZOLE SODIQUE SESQUIHYDRATE équivalant à PANTOPRAZOLE 20 mg - EUPANTOL 20 mg, comprimé gastro-résistant - INIPOMP 20 mg, comprimé gastro-résistant - PANTIPP 20 mg, comprimé gastro-résistant - PANTOZOL CONTROL 20 mg, comprimé gastro-résistant');

INSERT INTO specialite_groupe_generique (code_groupe, cis, role) VALUES
    ('711', '60065294', 'GENERIQUE'),
    ('711', '60670457', 'GENERIQUE'),
    ('711', '60789970', 'GENERIQUE'),
    ('711', '60905873', 'GENERIQUE'),
    ('711', '62257471', 'GENERIQUE'),
    ('711', '63873893', 'GENERIQUE'),
    ('711', '63896963', 'GENERIQUE'),
    ('711', '63973299', 'GENERIQUE'),
    ('711', '64033881', 'GENERIQUE'),
    ('711', '64121178', 'GENERIQUE'),
    ('711', '64544018', 'GENERIQUE'),
    ('711', '64895526', 'GENERIQUE'),
    ('711', '65109848', 'GENERIQUE'),
    ('711', '65220275', 'REFERENCE'),
    ('711', '65410328', 'GENERIQUE'),
    ('711', '65479580', 'GENERIQUE'),
    ('711', '66187344', 'GENERIQUE'),
    ('711', '66350332', 'GENERIQUE'),
    ('711', '66870977', 'GENERIQUE'),
    ('711', '67232155', 'REFERENCE'),
    ('711', '67471874', 'GENERIQUE'),
    ('711', '67655664', 'GENERIQUE'),
    ('711', '67719654', 'GENERIQUE'),
    ('711', '69424492', 'GENERIQUE');

INSERT INTO presentation (cip, cis, denomination, unites) VALUES
    ('3400921797534', '65479580', 'plaquette(s) polyamide aluminium PVC-Aluminium de 7 comprimé(s)', 7),
    ('3400921797763', '65479580', 'plaquette(s) polyamide aluminium PVC-Aluminium de 14 comprimé(s)', 14),
    ('3400921798074', '69424492', 'plaquette(s) polyamide aluminium PVC-Aluminium de 7 comprimé(s)', 7),
    ('3400921798135', '69424492', 'plaquette(s) polyamide aluminium PVC-Aluminium de 14 comprimé(s)', 14),
    ('3400922400914', '66870977', 'plaquette(s) aluminium de 7 comprimé(s)', 7),
    ('3400922401164', '66870977', 'plaquette(s) aluminium de 14 comprimé(s)', 14),
    ('3400922402406', '67471874', 'plaquette(s) aluminium de 28 comprimé(s)', 28),
    ('3400926765002', '60065294', 'plaquette(s) aluminium de 7 comprimé(s)', 7),
    ('3400926765170', '60065294', 'plaquette(s) aluminium de 14 comprimé(s)', 14),
    ('3400926765750', '64121178', 'plaquette(s) aluminium de 28 comprimé(s)', 28),
    ('3400927800481', '64544018', 'film(s) aluminium de 14 comprimé(s) sans dessicant', 14),
    ('3400927800542', '64544018', 'film(s) aluminium de 28 comprimé(s) sans dessicant', 28),
    ('3400927957949', '65410328', 'plaquette(s) aluminium de 7 comprimé(s)', 7),
    ('3400930112045', '67655664', 'plaquette(s) polyamide aluminium PVC de 14 comprimé(s)', 14),
    ('3400930112106', '67655664', 'plaquette(s) polyamide aluminium PVC de 28 comprimé(s)', 28),
    ('3400930133255', '64544018', 'flacon(s) polyéthylène haute densité (PEHD) de 28 comprimé(s) contenant un sachet de dessicant « 2 en 1 »', 28),
    ('3400930178782', '67655664', '1 flacon(s) polyéthylène haute densité (PEHD) de 28 comprimé(s)', 28),
    ('3400935584410', '65220275', 'plaquette(s) aluminium de 28 comprimé(s)', 28),
    ('3400935585301', '67232155', 'plaquette(s) aluminium de 28 comprimé(s)', 28),
    ('3400935974419', '65220275', 'plaquette(s) aluminium de 14 comprimé(s)', 14),
    ('3400938780802', '60670457', 'plaquette(s) aluminium de 14 comprimé(s)', 14),
    ('3400938781052', '60670457', 'plaquette(s) aluminium de 28 comprimé(s)', 28),
    ('3400938784015', '62257471', 'plaquette(s) aluminium polyamide PVC-Aluminium de 14 comprimé(s)', 14),
    ('3400938784305', '62257471', 'plaquette(s) aluminium polyamide PVC-Aluminium de 28 comprimé(s)', 28),
    ('3400939030104', '60905873', 'plaquette(s) thermoformée(s) aluminium de 14 comprimé(s)', 14),
    ('3400939030272', '60905873', 'plaquette(s) thermoformée(s) aluminium de 28 comprimé(s)', 28),
    ('3400939074856', '60789970', 'plaquette(s) aluminium de 14 comprimé(s)', 14),
    ('3400939075167', '60789970', 'plaquette(s) aluminium de 28 comprimé(s)', 28),
    ('3400939255439', '64033881', 'plaquette(s) polyamide aluminium PVC-Aluminium de 14 comprimé(s)', 14),
    ('3400939255729', '64033881', 'plaquette(s) polyamide aluminium PVC-Aluminium de 28 comprimé(s)', 28),
    ('3400939320694', '64895526', 'flacon(s) polyéthylène haute densité (PEHD) de 28 comprimé(s)', 28),
    ('3400939320755', '64895526', 'plaquette(s) aluminium de 14 comprimé(s)', 14),
    ('3400939320816', '64895526', 'plaquette(s) aluminium de 28 comprimé(s)', 28),
    ('3400939321646', '65410328', 'plaquette(s) aluminium de 14 comprimé(s)', 14),
    ('3400939321936', '65109848', 'flacon(s) polyéthylène haute densité (PEHD) de 28 comprimé(s)', 28),
    ('3400939322018', '65109848', 'plaquette(s) aluminium de 14 comprimé(s)', 14),
    ('3400939322186', '65109848', 'plaquette(s) aluminium de 28 comprimé(s)', 28),
    ('3400939388243', '63873893', 'plaquette(s) thermoformée(s) aluminium de 14 comprimé(s)', 14),
    ('3400939388472', '63873893', 'plaquette(s) thermoformée(s) aluminium de 28 comprimé(s)', 28),
    ('3400939524450', '66187344', 'plaquette(s) aluminium polyamide PVC-Aluminium de 14 comprimé(s)', 14),
    ('3400939524689', '66187344', 'plaquette(s) aluminium polyamide PVC-Aluminium de 28 comprimé(s)', 28),
    ('3400941657900', '66350332', 'film(s) aluminium de 7 comprimé(s) sans dessiccant', 7),
    ('3400941658099', '66350332', 'film(s) aluminium de 14 comprimé(s) sans dessiccant', 14),
    ('3400941883484', '67719654', 'plaquette(s) aluminium polyamide PVC de 14 comprimé(s)', 14),
    ('3400949336456', '63896963', 'plaquette(s) thermoformée(s) aluminium de 14 comprimé(s)', 14),
    ('3400949336517', '63896963', 'plaquette(s) thermoformée(s) aluminium de 28 comprimé(s)', 28),
    ('3400949337866', '63973299', 'plaquette(s) aluminium de 7 comprimé(s)', 7),
    ('3400949337927', '63973299', 'plaquette(s) aluminium de 14 comprimé(s)', 14),
    ('3400955027997', '64895526', '70 plaquette(s) aluminium de 1 comprimé(s)', 70),
    ('3400955040699', '67655664', 'plaquette(s) polyamide aluminium PVC de 60 comprimé(s)', 60),
    ('3400956246335', '67232155', 'plaquette(s) aluminium de 50 comprimé(s)', 50),
    ('3400956375066', '65220275', 'plaquette(s) aluminium de 50 comprimé(s)', 50);
