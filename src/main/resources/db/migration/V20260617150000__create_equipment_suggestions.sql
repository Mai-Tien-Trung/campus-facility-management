-- Create equipment_suggestions table for smart equipment recommendations
CREATE TABLE equipment_suggestions (
                                       id SERIAL PRIMARY KEY,
                                       venue_id INTEGER NOT NULL,
                                       equipment_id UUID NOT NULL,
                                       priority INTEGER NOT NULL DEFAULT 0,
                                       min_capacity INTEGER,
                                       max_capacity INTEGER,
                                       suggested_quantity INTEGER NOT NULL DEFAULT 1,
                                       is_active BOOLEAN NOT NULL DEFAULT TRUE,
                                       created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                       updated_at TIMESTAMP,

                                       CONSTRAINT fk_equipment_suggestions_venue_id
                                           FOREIGN KEY (venue_id) REFERENCES venues(id) ON DELETE CASCADE,
                                       CONSTRAINT fk_equipment_suggestions_equipment_id
                                           FOREIGN KEY (equipment_id) REFERENCES equipment(id) ON DELETE CASCADE,
                                       CONSTRAINT uk_equipment_suggestions_unique
                                           UNIQUE (venue_id, equipment_id)
);

-- Index for faster queries
CREATE INDEX idx_equipment_suggestions_venue_id ON equipment_suggestions(venue_id);
CREATE INDEX idx_equipment_suggestions_is_active ON equipment_suggestions(is_active);