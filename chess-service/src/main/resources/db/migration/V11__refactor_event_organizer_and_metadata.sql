-- 1. Create reusable event_organizer table
CREATE TABLE event_organizer (
    id UUID NOT NULL PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    url VARCHAR(255) NULL,
    CONSTRAINT uk_event_organizer_name UNIQUE (name)
);

-- 2. Add optional organizer_id and event_mode to event
ALTER TABLE event
    ADD COLUMN organizer_id UUID NULL,
    ADD COLUMN event_mode ENUM('OTB', 'ONLINE', 'HYBRID') NOT NULL DEFAULT 'OTB',
    ADD CONSTRAINT fk_event_organizer FOREIGN KEY (organizer_id) REFERENCES event_organizer (id) ON DELETE SET NULL;

-- 3. Create element collection tables for event platforms, time controls, and variants
CREATE TABLE event_platform_mapping (
    event_id UUID NOT NULL,
    platform ENUM('CHESSCOM', 'LICHESS', 'FIDE', 'FREESTYLE') NOT NULL,
    PRIMARY KEY (event_id, platform),
    CONSTRAINT fk_event_platform_event FOREIGN KEY (event_id) REFERENCES event (id) ON DELETE CASCADE
);

CREATE TABLE event_time_control_mapping (
    event_id UUID NOT NULL,
    time_control_category ENUM('BULLET', 'BLITZ', 'RAPID', 'CLASSICAL', 'CORRESPONDENCE') NOT NULL,
    PRIMARY KEY (event_id, time_control_category),
    CONSTRAINT fk_event_time_control_event FOREIGN KEY (event_id) REFERENCES event (id) ON DELETE CASCADE
);

CREATE TABLE event_variant_mapping (
    event_id UUID NOT NULL,
    variant ENUM('STANDARD', 'CHESS960', 'KING_OF_THE_HILL', 'THREE_CHECK', 'CRAZYHOUSE', 'ATOMIC', 'HORDE', 'RACING_KINGS') NOT NULL,
    PRIMARY KEY (event_id, variant),
    CONSTRAINT fk_event_variant_event FOREIGN KEY (event_id) REFERENCES event (id) ON DELETE CASCADE
);

-- 4. Migrate existing event.platform values without data loss
UPDATE event
SET event_mode = 'ONLINE'
WHERE platform IN ('CHESSCOM', 'LICHESS') AND (location IS NULL OR TRIM(location) = '');

INSERT INTO event_organizer (id, name, url)
SELECT UUID(), 'FIDE', 'https://www.fide.com' FROM DUAL
WHERE EXISTS (SELECT 1 FROM event WHERE platform = 'FIDE')
  AND NOT EXISTS (SELECT 1 FROM event_organizer WHERE name = 'FIDE');

INSERT INTO event_organizer (id, name, url)
SELECT UUID(), 'Freestyle Chess', 'https://www.freestyle-chess.com' FROM DUAL
WHERE EXISTS (SELECT 1 FROM event WHERE platform = 'FREESTYLE')
  AND NOT EXISTS (SELECT 1 FROM event_organizer WHERE name = 'Freestyle Chess');

INSERT INTO event_organizer (id, name, url)
SELECT UUID(), 'Chess.com', 'https://www.chess.com' FROM DUAL
WHERE EXISTS (SELECT 1 FROM event WHERE platform = 'CHESSCOM')
  AND NOT EXISTS (SELECT 1 FROM event_organizer WHERE name = 'Chess.com');

INSERT INTO event_organizer (id, name, url)
SELECT UUID(), 'Lichess', 'https://lichess.org' FROM DUAL
WHERE EXISTS (SELECT 1 FROM event WHERE platform = 'LICHESS')
  AND NOT EXISTS (SELECT 1 FROM event_organizer WHERE name = 'Lichess');

UPDATE event e
JOIN event_organizer o ON o.name = 'FIDE'
SET e.organizer_id = o.id
WHERE e.platform = 'FIDE';

UPDATE event e
JOIN event_organizer o ON o.name = 'Freestyle Chess'
SET e.organizer_id = o.id
WHERE e.platform = 'FREESTYLE';

UPDATE event e
JOIN event_organizer o ON o.name = 'Chess.com'
SET e.organizer_id = o.id
WHERE e.platform = 'CHESSCOM';

UPDATE event e
JOIN event_organizer o ON o.name = 'Lichess'
SET e.organizer_id = o.id
WHERE e.platform = 'LICHESS';

INSERT INTO event_platform_mapping (event_id, platform)
SELECT id, platform
FROM event
WHERE platform IN ('CHESSCOM', 'LICHESS');

INSERT INTO event_variant_mapping (event_id, variant)
SELECT id, CASE WHEN platform = 'FREESTYLE' THEN 'CHESS960' ELSE 'STANDARD' END
FROM event;

-- 5. Drop legacy mandatory platform column from event
ALTER TABLE event DROP COLUMN platform;

-- 6. Add indexes for event filtering and sorting
CREATE INDEX idx_event_date_from_date_to ON event (date_from, date_to);
CREATE INDEX idx_event_organizer_id ON event (organizer_id);
CREATE INDEX idx_event_mode ON event (event_mode);
