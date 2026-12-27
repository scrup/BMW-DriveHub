-- Jeu de démonstration local. Les prix, VIN et coordonnées sont fictifs.
-- Activer à la première application de V8 avec le profil Spring "demo".
DO $seed$
BEGIN
    IF current_database() <> 'bmw_catalogue_db'
       OR current_setting('catalogue.seed_demo', true) IS DISTINCT FROM 'on' THEN
        RETURN;
    END IF;

    IF EXISTS (SELECT FROM catalogue.categories)
       OR EXISTS (SELECT FROM catalogue.concessions)
       OR EXISTS (SELECT FROM catalogue.modeles_vehicules) THEN
        RAISE EXCEPTION 'Le catalogue doit être vide avant insertion des données de démonstration';
    END IF;

    INSERT INTO catalogue.categories (id, nom, description) VALUES
        (gen_random_uuid(), 'Sedan', 'Executive and performance saloons'),
        (gen_random_uuid(), 'SUV', 'BMW X sport activity vehicles'),
        (gen_random_uuid(), 'Coupé', 'Two-door sports cars'),
        (gen_random_uuid(), 'Gran Coupé', 'Four-door grand tourers'),
        (gen_random_uuid(), 'Touring', 'Long-distance estate cars');

    INSERT INTO catalogue.concessions (id, nom, adresse, ville, telephone) VALUES
        (gen_random_uuid(), 'BMW Tunis Lac', '12 avenue du Lac, Les Berges du Lac', 'Tunis', '+216 71 000 101'),
        (gen_random_uuid(), 'BMW Sousse Centre', '24 boulevard du Littoral', 'Sousse', '+216 73 000 102'),
        (gen_random_uuid(), 'BMW Sfax Sud', 'Route de Gabès, km 4', 'Sfax', '+216 74 000 103'),
        (gen_random_uuid(), 'BMW La Marsa', '8 avenue de la Corniche', 'La Marsa', '+216 71 000 104');

    CREATE TEMP TABLE demo_models ON COMMIT DROP AS
    SELECT gen_random_uuid() AS id, m.* FROM (VALUES
        (1, 'BMW M3 Competition', 'M Series', 'M xDrive Sedan', 'Sedan', '3.0 L M TwinPower Turbo inline-six',
         'ESSENCE', 530, 102400, 2026, true, true, 'sedan_m3_1795771470820', 650, '3.5 s', 290,
         '8-speed M Steptronic', 'M xDrive', '10.1 L/100 km', 'Merino Black / Kyalami Orange',
         'A four-door M car with a rear-biased all-wheel-drive system, adaptive suspension and carbon roof.'),
        (2, 'BMW X5 xDrive50e', 'X Series', 'M Sport Plug-in Hybrid', 'SUV', '3.0 L inline-six + eDrive motor',
         'HYBRIDE', 489, 94800, 2026, true, true, 'suv_x5_1795771471248', 700, '4.8 s', 250,
         '8-speed Steptronic', 'xDrive', '100 km electric range', 'Sensafin Cognac',
         'Plug-in hybrid SUV with electric commuting capability, two-axle air suspension and a panoramic roof.'),
        (3, 'BMW i7 xDrive60', '7 Series', 'Executive Lounge', 'Sedan', 'Dual BMW eDrive motors',
         'ELECTRIQUE', 544, 141900, 2026, true, true, 'electric_i7_1795771471977', 745, '4.7 s', 240,
         'Single-speed automatic', 'xDrive', '610 km WLTP', 'Smoke White Merino',
         'Electric luxury saloon with a quiet rear lounge, reclining seats and a panoramic glass roof.'),
        (4, 'BMW M4 Competition', 'M Series', 'M xDrive Coupé', 'Coupé', '3.0 L M TwinPower Turbo inline-six',
         'ESSENCE', 530, 108600, 2025, false, false, 'coupe_m4_1795771472948', 650, '3.4 s', 290,
         '8-speed M Steptronic', 'M xDrive', '10.0 L/100 km', 'Anthracite M Carbon',
         'A two-door coupé with M Carbon bucket seats, configurable steering and the M Driver’s Package.'),
        (5, 'BMW M8 Competition', 'M Series', 'Frozen Black Coupé', 'Coupé', '4.4 L M TwinPower Turbo V8',
         'ESSENCE', 625, 164800, 2025, false, false, 'single_flagship_hero_1796241366912', 750, '3.2 s', 305,
         '8-speed M Steptronic', 'M xDrive', '11.2 L/100 km', 'Black Merino / Carbon Fibre',
         'V8 grand tourer with active M differential, carbon ceramic brakes and the M Driver’s Package.'),
        (6, 'BMW i5 M60 xDrive', '5 Series', 'M Performance Touring', 'Touring', 'Dual BMW M eDrive motors',
         'ELECTRIQUE', 601, 99500, 2026, false, true, 'touring_i5_1795771472804', 820, '3.9 s', 230,
         'Single-speed automatic', 'xDrive', '480 km WLTP', 'Veganza Espresso Brown',
         'Electric Touring with split-folding rear seats, adaptive M suspension and all-wheel drive.'),
        (7, 'BMW 840d xDrive', '8 Series', 'M Sport Gran Coupé', 'Gran Coupé', '3.0 L TwinPower Turbo diesel inline-six',
         'DIESEL', 340, 118900, 2025, false, false, 'hero_flagship_1795771470879', 700, '5.1 s', 250,
         '8-speed Steptronic Sport', 'xDrive', '6.8 L/100 km', 'Ivory White Merino',
         'A long-wheelbase Gran Coupé combining four doors, a low roofline and six-cylinder diesel torque.'),
        (8, 'BMW X5 xDrive30d', 'X Series', 'xLine', 'SUV', '3.0 L mild-hybrid diesel inline-six',
         'DIESEL', 298, 86400, 2025, false, false, 'suv_x5_1795771471248', 670, '6.1 s', 233,
         '8-speed Steptronic', 'xDrive', '7.5 L/100 km', 'Black Sensafin',
         'Long-distance diesel SUV with a split tailgate, heated seats and adaptive cruise control.'),
        (9, 'BMW M4 Coupé', 'M Series', 'Six-speed manual', 'Coupé', '3.0 L M TwinPower Turbo inline-six',
         'ESSENCE', 480, 94900, 2026, false, false, 'coupe_m4_1795771472948', 550, '4.2 s', 250,
         '6-speed manual', 'Rear-wheel drive', '10.2 L/100 km', 'Silverstone Merino',
         'Rear-wheel-drive M4 with a manual gearbox, active M differential and adjustable chassis settings.'),
        (10, 'BMW i5 eDrive40', '5 Series', 'M Sport Sedan', 'Sedan', 'BMW eDrive synchronous motor',
         'ELECTRIQUE', 340, 76500, 2026, false, true, 'touring_i5_1795771472804', 430, '6.0 s', 193,
         'Single-speed automatic', 'Rear-wheel drive', '565 km WLTP', 'Black Veganza',
         'Electric executive sedan with rear-wheel drive, curved display and regenerative braking.')
    ) AS m(num, model, series, trim_name, category, engine, fuel, hp, price, model_year,
           featured, arrival, image, torque, acceleration, speed, gearbox, drive, consumption, interior, description);

    INSERT INTO catalogue.modeles_vehicules
        (id, categorie_id, nom, motorisation, carburant, puissance, prix_base, annee_modele,
         description, serie, finition, image_url, en_vedette, nouveaute)
    SELECT m.id, c.id, m.model, m.engine, m.fuel, m.hp, m.price, m.model_year,
           m.description, m.series, m.trim_name, '/src/assets/images/bmw_' || m.image || '.jpg', m.featured, m.arrival
    FROM demo_models m JOIN catalogue.categories c ON c.nom = m.category;

    INSERT INTO catalogue.modele_images (modele_id, position_image, url)
    SELECT id, 0, image_url FROM catalogue.modeles_vehicules;

    INSERT INTO catalogue.caracteristiques (id, modele_id, nom, valeur)
    SELECT gen_random_uuid(), m.id, spec.name, spec.val FROM demo_models m
    CROSS JOIN LATERAL (VALUES
        ('torqueNm', m.torque::text), ('acceleration0To100', m.acceleration),
        ('topSpeedKmh', m.speed::text), ('transmission', m.gearbox),
        ('drivetrain', m.drive), ('rangeOrConsumption', m.consumption), ('interiorTrim', m.interior)
    ) AS spec(name, val);

    INSERT INTO catalogue.exemplaires_vehicules (id, modele_id, concession_id, vin, couleur, kilometrage, statut)
    SELECT gen_random_uuid(), m.id, c.id, e.vin, e.color, e.km, e.state
    FROM (VALUES
        (1, 'Tunis',    'WBS33AY01TFA10001', 'Brooklyn Grey', 18, 'DISPONIBLE'),
        (1, 'Tunis',    'WBS33AY02TFA10002', 'Isle of Man Green', 26, 'DISPONIBLE'),
        (1, 'Sousse',   'WBS33AY03TFA10003', 'Alpine White', 39, 'RESERVE'),
        (2, 'Sousse',   '5UX43EU01T9B20001', 'Mineral White', 22, 'DISPONIBLE'),
        (2, 'Sousse',   '5UX43EU02T9B20002', 'Carbon Black', 15, 'DISPONIBLE'),
        (2, 'Tunis',    '5UX43EU03T9B20003', 'Manhattan Green', 54, 'DISPONIBLE'),
        (2, NULL,       '5UX43EU04T9B20004', 'Skyscraper Grey', 41, 'EN_TRANSFERT'),
        (3, 'La Marsa', 'WBY53EJ01TC310001', 'Tanzanite Blue', 11, 'DISPONIBLE'),
        (3, 'La Marsa', 'WBY53EJ02TC310002', 'Oxide Grey', 31, 'RESERVE'),
        (4, 'Sfax',     'WBS43AZ01SCD40001', 'Portimao Blue', 312, 'RESERVE'),
        (4, 'Sfax',     'WBS43AZ02SCD40002', 'Black Sapphire', 820, 'LIVRE'),
        (5, 'Tunis',    'WBSAE0C01SCE50001', 'Frozen Black', 124, 'VENDU'),
        (6, 'Tunis',    'WBY23FK01TCF60001', 'Sophisto Grey', 37, 'DISPONIBLE'),
        (6, 'Sfax',     'WBY23FK02TCF60002', 'Cape York Green', 14, 'EN_TRANSFERT'),
        (7, 'La Marsa', 'WBA7J2101SCG70001', 'Black Sapphire', 4820, 'EN_MAINTENANCE'),
        (8, 'Sfax',     'WBA11EV01S9H80001', 'Mineral White', 130, 'DISPONIBLE'),
        (8, 'Sfax',     'WBA11EV02S9H80002', 'Phytonic Blue', 53, 'DISPONIBLE'),
        (8, 'Sfax',     'WBA11EV03S9H80003', 'Black Sapphire', 48, 'DISPONIBLE'),
        (9, 'Sousse',   'WBS13AZ01TCJ90001', 'Portimao Blue', 19, 'DISPONIBLE'),
        (10,'La Marsa', 'WBY21FK01TCK10001', 'Skyscraper Grey', 30, 'DISPONIBLE'),
        (10,'La Marsa', 'WBY21FK02TCK10002', 'Alpine White', 46, 'DISPONIBLE'),
        (10,'Tunis',    'WBY21FK03TCK10003', 'Carbon Black', 91, 'VENDU')
    ) AS e(num, city, vin, color, km, state)
    JOIN demo_models m USING (num)
    LEFT JOIN catalogue.concessions c ON c.ville = e.city;

    INSERT INTO catalogue.transferts (id, exemplaire_id, origine_id, destination_id, statut,
                                       date_demande, date_expedition, date_reception)
    SELECT gen_random_uuid(), e.id, a.id, b.id, t.state, now() - t.requested,
           now() - t.shipped, now() - t.received
    FROM (VALUES
        ('5UX43EU04T9B20004', 'Sousse', 'Sfax', 'EXPEDIE', interval '2 days', interval '5 hours', NULL::interval),
        ('WBY23FK02TCF60002', 'Sfax', 'Tunis', 'DEMANDE', interval '3 hours', NULL, NULL),
        ('WBY53EJ01TC310001', 'Tunis', 'La Marsa', 'RECEPTIONNE', interval '8 days', interval '7 days', interval '6 days'),
        ('WBS13AZ01TCJ90001', 'Sousse', 'Tunis', 'ANNULE', interval '4 days', NULL, NULL)
    ) AS t(vin, origin, destination, state, requested, shipped, received)
    JOIN catalogue.exemplaires_vehicules e USING (vin)
    JOIN catalogue.concessions a ON a.ville = t.origin
    JOIN catalogue.concessions b ON b.ville = t.destination;

    WITH inventory AS (
        SELECT modele_id, concession_id FROM catalogue.exemplaires_vehicules WHERE concession_id IS NOT NULL
        UNION
        SELECT e.modele_id, t.origine_id FROM catalogue.transferts t
        JOIN catalogue.exemplaires_vehicules e ON e.id = t.exemplaire_id
    )
    INSERT INTO catalogue.stocks (id, modele_id, concession_id, quantite_disponible, seuil_alerte)
    SELECT gen_random_uuid(), i.modele_id, i.concession_id, count(e.id), 1
    FROM inventory i LEFT JOIN catalogue.exemplaires_vehicules e
      ON e.modele_id = i.modele_id AND e.concession_id = i.concession_id AND e.statut = 'DISPONIBLE'
    GROUP BY i.modele_id, i.concession_id;

    IF (SELECT count(*) FROM catalogue.modeles_vehicules) <> 10
        OR (SELECT count(*) FROM catalogue.caracteristiques) <> 70
        OR (SELECT count(*) FROM catalogue.exemplaires_vehicules) <> 22
        OR (SELECT count(*) FROM catalogue.transferts) <> 4
        OR (SELECT sum(quantite_disponible) FROM catalogue.stocks) <> 13 THEN
        RAISE EXCEPTION 'Jeu de démonstration incomplet';
    END IF;
END
$seed$;
