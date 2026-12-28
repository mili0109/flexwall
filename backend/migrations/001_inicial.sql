CREATE TABLE categories (
  id SERIAL PRIMARY KEY,
  slug TEXT NOT NULL UNIQUE,
  name TEXT NOT NULL,
  position INT NOT NULL DEFAULT 0
);

CREATE TABLE authors (
  id SERIAL PRIMARY KEY,
  name TEXT NOT NULL UNIQUE
);

CREATE TABLE licenses (
  id SERIAL PRIMARY KEY,
  name TEXT NOT NULL UNIQUE,
  url TEXT
);

CREATE TABLE wallpapers (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  title TEXT NOT NULL,
  description TEXT,
  category_id INT REFERENCES categories(id) ON DELETE SET NULL,
  author_id INT NOT NULL REFERENCES authors(id),
  license_id INT NOT NULL REFERENCES licenses(id),
  attribution TEXT,
  media_type TEXT NOT NULL CHECK (media_type IN ('VIDEO', 'GIF', 'IMAGE')),
  mime_type TEXT NOT NULL,
  media_key TEXT NOT NULL,
  thumbnail_key TEXT NOT NULL,
  width INT NOT NULL CHECK (width > 0),
  height INT NOT NULL CHECK (height > 0),
  duration_ms INT,
  size_bytes BIGINT NOT NULL,
  published BOOLEAN NOT NULL DEFAULT FALSE,
  featured BOOLEAN NOT NULL DEFAULT FALSE,
  download_count INT NOT NULL DEFAULT 0,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX wallpapers_recent ON wallpapers (created_at DESC, id) WHERE published;
CREATE INDEX wallpapers_popular ON wallpapers (download_count DESC, id) WHERE published;
CREATE INDEX wallpapers_category ON wallpapers (category_id);

CREATE TABLE tags (
  id SERIAL PRIMARY KEY,
  name TEXT NOT NULL UNIQUE
);

CREATE TABLE wallpaper_tags (
  wallpaper_id UUID NOT NULL REFERENCES wallpapers(id) ON DELETE CASCADE,
  tag_id INT NOT NULL REFERENCES tags(id) ON DELETE CASCADE,
  PRIMARY KEY (wallpaper_id, tag_id)
);
CREATE INDEX wallpaper_tags_tag ON wallpaper_tags (tag_id);

INSERT INTO categories (slug, name, position) VALUES
  ('abstractos', 'Abstractos', 1),
  ('espacio', 'Espacio', 2),
  ('naturaleza', 'Naturaleza', 3),
  ('minimalistas', 'Minimalistas', 4),
  ('tecnologia', 'Tecnología', 5),
  ('cyberpunk', 'Cyberpunk', 6),
  ('anime-ilustracion', 'Anime e ilustración', 7);

INSERT INTO licenses (name, url) VALUES
  ('CC0 1.0', 'https://creativecommons.org/publicdomain/zero/1.0/deed.es'),
  ('CC BY 4.0', 'https://creativecommons.org/licenses/by/4.0/deed.es'),
  ('Obra propia', NULL);
