CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- Seed default accounts (passwords documented in README / .env.example)
-- admin@gigstub.in / Admin@GigStub2026!
-- fan@gigstub.in   / Fan@GigStub2026!
INSERT INTO users (id, email, password_hash, full_name, role)
VALUES
    ('00000000-0000-0000-0000-000000000001', 'admin@gigstub.in', crypt('Admin@GigStub2026!', gen_salt('bf', 10)), 'Karthik Subramanian', 'ADMIN'),
    ('00000000-0000-0000-0000-000000000002', 'fan@gigstub.in', crypt('Fan@GigStub2026!', gen_salt('bf', 10)), 'Ananya Rao', 'USER');

-- Seed 6 venues across Chennai, Bengaluru, and Hyderabad
INSERT INTO venues (id, name, city, address, capacity)
VALUES
    ('11111111-1111-1111-1111-111111111101', 'The Music Academy — TTK Auditorium', 'Chennai', '168 TTK Road, Alwarpet, Chennai 600014', 76),
    ('11111111-1111-1111-1111-111111111102', 'Phoenix Courtyard Stage', 'Chennai', '142 Velachery Main Rd, Velachery, Chennai 600042', 66),
    ('11111111-1111-1111-1111-111111111103', 'The Humming Tree', 'Bengaluru', '949 12th Main Rd, HAL 2nd Stage, Indiranagar, Bengaluru 560038', 62),
    ('11111111-1111-1111-1111-111111111104', 'Jayamahal Palace Grounds', 'Bengaluru', '1 Jayamahal Main Rd, Bengaluru 560006', 80),
    ('11111111-1111-1111-1111-111111111105', 'EXT — Banjara Hills', 'Hyderabad', 'Road No. 12, Banjara Hills, Hyderabad 500034', 62),
    ('11111111-1111-1111-1111-111111111106', 'Shilpakala Vedika', 'Hyderabad', 'HITEC City, Madhapur, Hyderabad 500081', 80);

-- Venue Sections (3 sections per venue)
INSERT INTO venue_sections (id, venue_id, name, code, display_order)
VALUES
    -- Chennai: Music Academy
    ('22222222-2222-2222-2222-222222220101', '11111111-1111-1111-1111-111111111101', 'Orchestra Pit', 'PIT', 1),
    ('22222222-2222-2222-2222-222222220102', '11111111-1111-1111-1111-111111111101', 'Main Hall', 'FLR', 2),
    ('22222222-2222-2222-2222-222222220103', '11111111-1111-1111-1111-111111111101', 'Balcony', 'BAL', 3),
    -- Chennai: Phoenix Courtyard
    ('22222222-2222-2222-2222-222222220201', '11111111-1111-1111-1111-111111111102', 'Front Stage', 'FRT', 1),
    ('22222222-2222-2222-2222-222222220202', '11111111-1111-1111-1111-111111111102', 'Courtyard Floor', 'CTY', 2),
    ('22222222-2222-2222-2222-222222220203', '11111111-1111-1111-1111-111111111102', 'Terrace Deck', 'TER', 3),
    -- Bengaluru: Humming Tree
    ('22222222-2222-2222-2222-222222220301', '11111111-1111-1111-1111-111111111103', 'Stage Rail', 'RAL', 1),
    ('22222222-2222-2222-2222-222222220302', '11111111-1111-1111-1111-111111111103', 'Floor', 'FLR', 2),
    ('22222222-2222-2222-2222-222222220303', '11111111-1111-1111-1111-111111111103', 'Mezzanine', 'MEZ', 3),
    -- Bengaluru: Jayamahal Palace Grounds
    ('22222222-2222-2222-2222-222222220401', '11111111-1111-1111-1111-111111111104', 'Fan Pit', 'PIT', 1),
    ('22222222-2222-2222-2222-222222220402', '11111111-1111-1111-1111-111111111104', 'Lawn Arena', 'LWN', 2),
    ('22222222-2222-2222-2222-222222220403', '11111111-1111-1111-1111-111111111104', 'Riser Deck', 'RSR', 3),
    -- Hyderabad: EXT Banjara Hills
    ('22222222-2222-2222-2222-222222220501', '11111111-1111-1111-1111-111111111105', 'Front Barricade', 'BRC', 1),
    ('22222222-2222-2222-2222-222222220502', '11111111-1111-1111-1111-111111111105', 'Main Room', 'ROM', 2),
    ('22222222-2222-2222-2222-222222220503', '11111111-1111-1111-1111-111111111105', 'Upper Loft', 'LFT', 3),
    -- Hyderabad: Shilpakala Vedika
    ('22222222-2222-2222-2222-222222220601', '11111111-1111-1111-1111-111111111106', 'Gold Circle', 'GLD', 1),
    ('22222222-2222-2222-2222-222222220602', '11111111-1111-1111-1111-111111111106', 'Auditorium', 'AUD', 2),
    ('22222222-2222-2222-2222-222222220603', '11111111-1111-1111-1111-111111111106', 'Gallery', 'GAL', 3);

-- Generate seats deterministically for each section
WITH section_rows(section_id, row_label, seat_count) AS (
    VALUES
        -- Music Academy (76 seats)
        ('22222222-2222-2222-2222-222222220101'::uuid, 'A', 8),
        ('22222222-2222-2222-2222-222222220101'::uuid, 'B', 8),
        ('22222222-2222-2222-2222-222222220102'::uuid, 'C', 10),
        ('22222222-2222-2222-2222-222222220102'::uuid, 'D', 10),
        ('22222222-2222-2222-2222-222222220102'::uuid, 'E', 10),
        ('22222222-2222-2222-2222-222222220102'::uuid, 'F', 10),
        ('22222222-2222-2222-2222-222222220103'::uuid, 'G', 10),
        ('22222222-2222-2222-2222-222222220103'::uuid, 'H', 10),
        -- Phoenix Courtyard (66 seats)
        ('22222222-2222-2222-2222-222222220201'::uuid, 'A', 10),
        ('22222222-2222-2222-2222-222222220201'::uuid, 'B', 10),
        ('22222222-2222-2222-2222-222222220202'::uuid, 'C', 10),
        ('22222222-2222-2222-2222-222222220202'::uuid, 'D', 10),
        ('22222222-2222-2222-2222-222222220202'::uuid, 'E', 10),
        ('22222222-2222-2222-2222-222222220203'::uuid, 'F', 8),
        ('22222222-2222-2222-2222-222222220203'::uuid, 'G', 8),
        -- Humming Tree (62 seats)
        ('22222222-2222-2222-2222-222222220301'::uuid, 'A', 8),
        ('22222222-2222-2222-2222-222222220301'::uuid, 'B', 8),
        ('22222222-2222-2222-2222-222222220302'::uuid, 'C', 10),
        ('22222222-2222-2222-2222-222222220302'::uuid, 'D', 10),
        ('22222222-2222-2222-2222-222222220302'::uuid, 'E', 10),
        ('22222222-2222-2222-2222-222222220303'::uuid, 'F', 8),
        ('22222222-2222-2222-2222-222222220303'::uuid, 'G', 8),
        -- Jayamahal Palace Grounds (80 seats)
        ('22222222-2222-2222-2222-222222220401'::uuid, 'A', 10),
        ('22222222-2222-2222-2222-222222220401'::uuid, 'B', 10),
        ('22222222-2222-2222-2222-222222220401'::uuid, 'C', 10),
        ('22222222-2222-2222-2222-222222220402'::uuid, 'D', 10),
        ('22222222-2222-2222-2222-222222220402'::uuid, 'E', 10),
        ('22222222-2222-2222-2222-222222220402'::uuid, 'F', 10),
        ('22222222-2222-2222-2222-222222220403'::uuid, 'G', 10),
        ('22222222-2222-2222-2222-222222220403'::uuid, 'H', 10),
        -- EXT Banjara Hills (62 seats)
        ('22222222-2222-2222-2222-222222220501'::uuid, 'A', 8),
        ('22222222-2222-2222-2222-222222220501'::uuid, 'B', 8),
        ('22222222-2222-2222-2222-222222220502'::uuid, 'C', 10),
        ('22222222-2222-2222-2222-222222220502'::uuid, 'D', 10),
        ('22222222-2222-2222-2222-222222220502'::uuid, 'E', 10),
        ('22222222-2222-2222-2222-222222220503'::uuid, 'F', 8),
        ('22222222-2222-2222-2222-222222220503'::uuid, 'G', 8),
        -- Shilpakala Vedika (80 seats)
        ('22222222-2222-2222-2222-222222220601'::uuid, 'A', 10),
        ('22222222-2222-2222-2222-222222220601'::uuid, 'B', 10),
        ('22222222-2222-2222-2222-222222220602'::uuid, 'C', 10),
        ('22222222-2222-2222-2222-222222220602'::uuid, 'D', 10),
        ('22222222-2222-2222-2222-222222220602'::uuid, 'E', 10),
        ('22222222-2222-2222-2222-222222220602'::uuid, 'F', 10),
        ('22222222-2222-2222-2222-222222220603'::uuid, 'G', 10),
        ('22222222-2222-2222-2222-222222220603'::uuid, 'H', 10)
)
INSERT INTO seats (id, venue_id, section_id, row_label, seat_number, seat_code)
SELECT
    md5(vs.id::text || '-' || sr.row_label || '-' || gs.num::text)::uuid,
    vs.venue_id,
    vs.id,
    sr.row_label,
    gs.num,
    vs.code || '-' || sr.row_label || lpad(gs.num::text, 2, '0')
FROM section_rows sr
JOIN venue_sections vs ON vs.id = sr.section_id
CROSS JOIN LATERAL generate_series(1, sr.seat_count) AS gs(num);

-- Seed 10 realistic events across Chennai, Bengaluru, and Hyderabad
INSERT INTO events (id, venue_id, slug, title, artist_lineup, genre, description, poster_tag, event_date, doors_open_at, status, created_by)
VALUES
    (
        '33333333-3333-3333-3333-333333330001',
        '11111111-1111-1111-1111-111111111101',
        'agam-aching-for-the-sun-chennai',
        'Agam: Aching For The Sun Tour',
        'Agam ft. Harish Sivaramakrishnan, Praveen Kumar & Jagadish Natarajan',
        'Carnatic Prog Rock',
        'Bengaluru and Chennai''s flagship Carnatic progressive outfit returns to TTK Auditorium for a two-hour full-production hometown set with brass, strings, and new material from their fourth studio record.',
        'TOUR ''27',
        '2027-01-16T14:00:00Z',
        '2027-01-16T12:45:00Z',
        'PUBLISHED',
        '00000000-0000-0000-0000-000000000001'
    ),
    (
        '33333333-3333-3333-3333-333333330002',
        '11111111-1111-1111-1111-111111111104',
        'thaikkudam-bridge-namah-bengaluru',
        'Thaikkudam Bridge: Namah Open Air',
        'Thaikkudam Bridge + Parvaaz (Special Guest Set)',
        'Folk Rock Fusion',
        'A massive open-air double bill under the palms at Jayamahal Palace Grounds. Expect heavy violin riffs, Malayalam-rock anthems, and an opening dusk set by Bengaluru''s own Parvaaz.',
        'OPEN AIR',
        '2027-01-23T13:30:00Z',
        '2027-01-23T12:00:00Z',
        'PUBLISHED',
        '00000000-0000-0000-0000-000000000001'
    ),
    (
        '33333333-3333-3333-3333-333333330003',
        '11111111-1111-1111-1111-111111111103',
        'thermal-and-a-quarter-30-years-blr',
        'Thermal And A Quarter: XXX Bangalore',
        'Thermal And A Quarter, Bruce Lee Mani & Rajeev Rajagopal',
        'Bangalore Rock',
        'Three decades of tight three-piece grooves, sardonic city stories, and blistering Telecaster solos inside Indiranagar''s beloved Humming Tree room.',
        '30 YRS LIVE',
        '2027-01-30T15:00:00Z',
        '2027-01-30T13:45:00Z',
        'PUBLISHED',
        '00000000-0000-0000-0000-000000000001'
    ),
    (
        '33333333-3333-3333-3333-333333330004',
        '11111111-1111-1111-1111-111111111106',
        'southside-cypher-hanumankind-broda-v-hyd',
        'Southside Cypher: Hanumankind x Broda V',
        'Hanumankind, Broda V, Yungsta & DJ Sa',
        'Desi Hip-Hop',
        'Sub-bass, rapid-fire bilingual bars, and live cypher energy collide at Shilpakala Vedika. Four heavyweights on one custom rig for Hyderabad''s loudest winter night.',
        'ONE NIGHT',
        '2027-02-06T14:30:00Z',
        '2027-02-06T13:00:00Z',
        'PUBLISHED',
        '00000000-0000-0000-0000-000000000001'
    ),
    (
        '33333333-3333-3333-3333-333333330005',
        '11111111-1111-1111-1111-111111111102',
        'the-f16s-skrat-chennai-courtyard',
        'The F16s + Skrat: East Coast Riot',
        'The F16s, Skrat & Easy Wanderlings',
        'Indie Electro-Rock',
        'Chennai indie royalty takes over Phoenix Courtyard for a sweaty Saturday evening of synth-punk hooks, fuzz bass, and hometown nostalgia.',
        'HOMETOWN',
        '2027-02-13T13:30:00Z',
        '2027-02-13T12:15:00Z',
        'PUBLISHED',
        '00000000-0000-0000-0000-000000000001'
    ),
    (
        '33333333-3333-3333-3333-333333330006',
        '11111111-1111-1111-1111-111111111104',
        'when-chai-met-toast-taba-chake-blr',
        'When Chai Met Toast: Yellow Tape Live',
        'When Chai Met Toast + Taba Chake',
        'Indie Folk',
        'Acoustic banjos, brass horn sections, and sing-along choruses under string lights at Jayamahal Palace. Supported by Arunachal fingerstyle songwriter Taba Chake.',
        'ALBUM TOUR',
        '2027-02-20T13:00:00Z',
        '2027-02-20T11:45:00Z',
        'PUBLISHED',
        '00000000-0000-0000-0000-000000000001'
    ),
    (
        '33333333-3333-3333-3333-333333330007',
        '11111111-1111-1111-1111-111111111106',
        'indian-ocean-swarathma-jhini-hyderabad',
        'Indian Ocean x Swarathma: Jhini Nights',
        'Indian Ocean + Swarathma',
        'Contemporary Fusion',
        'From Kandisa to Topiwalleh, two pioneering Indian folk-rock collectives share one stage in Madhapur for an extended seated-and-standing evening.',
        'CO-HEADLINE',
        '2027-02-27T13:30:00Z',
        '2027-02-27T12:15:00Z',
        'PUBLISHED',
        '00000000-0000-0000-0000-000000000001'
    ),
    (
        '33333333-3333-3333-3333-333333330008',
        '11111111-1111-1111-1111-111111111105',
        'parikrama-girish-chronicles-hyderabad',
        'Parikrama: Loud Over Banjara Hills',
        'Parikrama + Girish And The Chronicles',
        'Classic Hard Rock',
        'Unfiltered Hammond organ swells, twin-guitar harmonies, and Gangtok hard-rock power inside EXT Banjara Hills. Limited 62-seat intimate club press.',
        'CLUB PRESS',
        '2027-03-06T15:00:00Z',
        '2027-03-06T13:45:00Z',
        'PUBLISHED',
        '00000000-0000-0000-0000-000000000001'
    ),
    (
        '33333333-3333-3333-3333-333333330009',
        '11111111-1111-1111-1111-111111111101',
        'pradeep-kumar-sanjeev-t-madras-nocturne',
        'Pradeep Kumar & Sanjeev T: Madras Nocturne',
        'Pradeep Kumar, Sanjeev T & Sean Roldan Trio',
        'Acoustic & Soul',
        'An intimate late-evening showcase of Tamil indie originals, stripped-back film rearrangements, and Carnatic guitar improvisations in Alwarpet.',
        'LATE SHOW',
        '2027-03-13T14:00:00Z',
        '2027-03-13T12:45:00Z',
        'PUBLISHED',
        '00000000-0000-0000-0000-000000000001'
    ),
    (
        '33333333-3333-3333-3333-333333330010',
        '11111111-1111-1111-1111-111111111103',
        'midival-punditz-karsh-kale-lifafa-blr',
        'Midival Punditz x Karsh Kale: Analog Monsoon',
        'Midival Punditz, Karsh Kale & Lifafa',
        'Electronic Fusion',
        'Modular synths, live tabla duels, and Lifafa''s brooding baritone synth-pop inside Indiranagar''s tightest acoustic box. Strict 62-ticket capacity.',
        'LATE NIGHT',
        '2027-03-20T15:30:00Z',
        '2027-03-20T14:15:00Z',
        'PUBLISHED',
        '00000000-0000-0000-0000-000000000001'
    );

-- Price tiers per event & section (in paise: 99900 = INR 999)
INSERT INTO event_price_tiers (id, event_id, section_id, tier_name, price_paise, currency)
VALUES
    -- Event 1: Agam @ Music Academy
    (md5('ev1-pit')::uuid, '33333333-3333-3333-3333-333333330001', '22222222-2222-2222-2222-222222220101', 'Orchestra Pit', 249900, 'INR'),
    (md5('ev1-flr')::uuid, '33333333-3333-3333-3333-333333330001', '22222222-2222-2222-2222-222222220102', 'Main Hall', 169900, 'INR'),
    (md5('ev1-bal')::uuid, '33333333-3333-3333-3333-333333330001', '22222222-2222-2222-2222-222222220103', 'Balcony', 99900, 'INR'),
    -- Event 2: Thaikkudam Bridge @ Jayamahal
    (md5('ev2-pit')::uuid, '33333333-3333-3333-3333-333333330002', '22222222-2222-2222-2222-222222220401', 'Fan Pit', 299900, 'INR'),
    (md5('ev2-lwn')::uuid, '33333333-3333-3333-3333-333333330002', '22222222-2222-2222-2222-222222220402', 'Lawn Arena', 189900, 'INR'),
    (md5('ev2-rsr')::uuid, '33333333-3333-3333-3333-333333330002', '22222222-2222-2222-2222-222222220403', 'Riser Deck', 119900, 'INR'),
    -- Event 3: TAAQ @ Humming Tree
    (md5('ev3-ral')::uuid, '33333333-3333-3333-3333-333333330003', '22222222-2222-2222-2222-222222220301', 'Stage Rail', 199900, 'INR'),
    (md5('ev3-flr')::uuid, '33333333-3333-3333-3333-333333330003', '22222222-2222-2222-2222-222222220302', 'Floor', 139900, 'INR'),
    (md5('ev3-mez')::uuid, '33333333-3333-3333-3333-333333330003', '22222222-2222-2222-2222-222222220303', 'Mezzanine', 89900, 'INR'),
    -- Event 4: Southside Cypher @ Shilpakala Vedika
    (md5('ev4-gld')::uuid, '33333333-3333-3333-3333-333333330004', '22222222-2222-2222-2222-222222220601', 'Gold Circle', 329900, 'INR'),
    (md5('ev4-aud')::uuid, '33333333-3333-3333-3333-333333330004', '22222222-2222-2222-2222-222222220602', 'Auditorium', 219900, 'INR'),
    (md5('ev4-gal')::uuid, '33333333-3333-3333-3333-333333330004', '22222222-2222-2222-2222-222222220603', 'Gallery', 129900, 'INR'),
    -- Event 5: The F16s @ Phoenix Courtyard
    (md5('ev5-frt')::uuid, '33333333-3333-3333-3333-333333330005', '22222222-2222-2222-2222-222222220201', 'Front Stage', 189900, 'INR'),
    (md5('ev5-cty')::uuid, '33333333-3333-3333-3333-333333330005', '22222222-2222-2222-2222-222222220202', 'Courtyard Floor', 129900, 'INR'),
    (md5('ev5-ter')::uuid, '33333333-3333-3333-3333-333333330005', '22222222-2222-2222-2222-222222220203', 'Terrace Deck', 79900, 'INR'),
    -- Event 6: WCMT @ Jayamahal
    (md5('ev6-pit')::uuid, '33333333-3333-3333-3333-333333330006', '22222222-2222-2222-2222-222222220401', 'Fan Pit', 269900, 'INR'),
    (md5('ev6-lwn')::uuid, '33333333-3333-3333-3333-333333330006', '22222222-2222-2222-2222-222222220402', 'Lawn Arena', 179900, 'INR'),
    (md5('ev6-rsr')::uuid, '33333333-3333-3333-3333-333333330006', '22222222-2222-2222-2222-222222220403', 'Riser Deck', 109900, 'INR'),
    -- Event 7: Indian Ocean @ Shilpakala Vedika
    (md5('ev7-gld')::uuid, '33333333-3333-3333-3333-333333330007', '22222222-2222-2222-2222-222222220601', 'Gold Circle', 249900, 'INR'),
    (md5('ev7-aud')::uuid, '33333333-3333-3333-3333-333333330007', '22222222-2222-2222-2222-222222220602', 'Auditorium', 169900, 'INR'),
    (md5('ev7-gal')::uuid, '33333333-3333-3333-3333-333333330007', '22222222-2222-2222-2222-222222220603', 'Gallery', 99900, 'INR'),
    -- Event 8: Parikrama @ EXT Banjara Hills
    (md5('ev8-brc')::uuid, '33333333-3333-3333-3333-333333330008', '22222222-2222-2222-2222-222222220501', 'Front Barricade', 219900, 'INR'),
    (md5('ev8-rom')::uuid, '33333333-3333-3333-3333-333333330008', '22222222-2222-2222-2222-222222220502', 'Main Room', 149900, 'INR'),
    (md5('ev8-lft')::uuid, '33333333-3333-3333-3333-333333330008', '22222222-2222-2222-2222-222222220503', 'Upper Loft', 89900, 'INR'),
    -- Event 9: Pradeep Kumar & Sanjeev T @ Music Academy
    (md5('ev9-pit')::uuid, '33333333-3333-3333-3333-333333330009', '22222222-2222-2222-2222-222222220101', 'Orchestra Pit', 349900, 'INR'),
    (md5('ev9-flr')::uuid, '33333333-3333-3333-3333-333333330009', '22222222-2222-2222-2222-222222220102', 'Main Hall', 199900, 'INR'),
    (md5('ev9-bal')::uuid, '33333333-3333-3333-3333-333333330009', '22222222-2222-2222-2222-222222220103', 'Balcony', 129900, 'INR'),
    -- Event 10: Midival Punditz x Karsh Kale @ Humming Tree
    (md5('ev10-ral')::uuid, '33333333-3333-3333-3333-333333330010', '22222222-2222-2222-2222-222222220301', 'Stage Rail', 259900, 'INR'),
    (md5('ev10-flr')::uuid, '33333333-3333-3333-3333-333333330010', '22222222-2222-2222-2222-222222220302', 'Floor', 179900, 'INR'),
    (md5('ev10-mez')::uuid, '33333333-3333-3333-3333-333333330010', '22222222-2222-2222-2222-222222220303', 'Mezzanine', 119900, 'INR');
