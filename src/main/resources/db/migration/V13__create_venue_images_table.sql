CREATE TABLE venue_images (
    id BIGSERIAL PRIMARY KEY,
    image_url VARCHAR(255) NOT NULL,
    venue_id INTEGER REFERENCES venues(id) ON DELETE CASCADE
);