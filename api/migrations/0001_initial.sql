-- Up Migration

CREATE TABLE users (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  auth_subject text NOT NULL UNIQUE,
  -- Goes up by one on every write the user makes. Each changed row is stamped
  -- with the new value, so a device can ask for "everything after version N".
  sync_version bigint NOT NULL DEFAULT 0,
  created_at timestamptz NOT NULL DEFAULT now()
);

-- Devices create ids offline, so ids are only unique per user. The composite
-- keys also stop an item from ever pointing at another user's location.
CREATE TABLE locations (
  user_id uuid NOT NULL REFERENCES users (id) ON DELETE CASCADE,
  id uuid NOT NULL,
  name text NOT NULL CHECK (length(name) BETWEEN 1 AND 100),
  version bigint NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  -- Deletes are kept as markers so other devices learn about them on sync.
  deleted_at timestamptz,
  PRIMARY KEY (user_id, id)
);

CREATE TABLE items (
  user_id uuid NOT NULL REFERENCES users (id) ON DELETE CASCADE,
  id uuid NOT NULL,
  location_id uuid NOT NULL,
  name text NOT NULL CHECK (length(name) BETWEEN 1 AND 200),
  barcode text CHECK (barcode ~ '^[0-9A-Za-z-]{1,64}$'),
  quantity integer NOT NULL CHECK (quantity >= 0),
  -- The item counts as running low at or below this. NULL turns it off.
  low_stock_threshold integer CHECK (low_stock_threshold >= 0),
  expires_on date,
  version bigint NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  deleted_at timestamptz,
  PRIMARY KEY (user_id, id),
  FOREIGN KEY (user_id, location_id) REFERENCES locations (user_id, id)
);

CREATE INDEX locations_sync_idx ON locations (user_id, version);
CREATE INDEX items_sync_idx ON items (user_id, version);
CREATE INDEX items_location_idx ON items (user_id, location_id) WHERE deleted_at IS NULL;
CREATE INDEX items_expiry_idx ON items (expires_on)
  WHERE deleted_at IS NULL AND expires_on IS NOT NULL;

-- Down Migration

DROP TABLE items;
DROP TABLE locations;
DROP TABLE users;
