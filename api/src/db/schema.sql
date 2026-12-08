-- Esquema de TallerPro (PostgreSQL). Se puede ejecutar varias veces.
CREATE TABLE IF NOT EXISTS users (
  id            SERIAL PRIMARY KEY,
  name          TEXT        NOT NULL,
  email         TEXT        NOT NULL UNIQUE,
  phone         TEXT,
  password_hash TEXT        NOT NULL,
  role          TEXT        NOT NULL CHECK (role IN ('OWNER', 'WORKER')),
  created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Tokens FCM de cada celular con sesión abierta
CREATE TABLE IF NOT EXISTS devices (
  id         SERIAL PRIMARY KEY,
  user_id    INT         NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  token      TEXT        NOT NULL UNIQUE,
  platform   TEXT        NOT NULL DEFAULT 'android',
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS contact_messages (
  id         SERIAL PRIMARY KEY,
  user_id    INT         REFERENCES users(id) ON DELETE SET NULL,
  subject    TEXT        NOT NULL,
  message    TEXT        NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Obras del taller (a dónde van herramientas y material)
CREATE TABLE IF NOT EXISTS projects (
  id         SERIAL PRIMARY KEY,
  name       TEXT        NOT NULL,
  client     TEXT,
  address    TEXT,
  active     BOOLEAN     NOT NULL DEFAULT true,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Proceso 1: herramientas y préstamos
CREATE TABLE IF NOT EXISTS tools (
  id          SERIAL PRIMARY KEY,
  name        TEXT        NOT NULL,
  code        TEXT        NOT NULL UNIQUE,          -- lo que contiene el QR
  description TEXT,
  status      TEXT        NOT NULL DEFAULT 'AVAILABLE'
                          CHECK (status IN ('AVAILABLE', 'LOANED', 'MAINTENANCE')),
  created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS loans (
  id               SERIAL PRIMARY KEY,
  tool_id          INT         NOT NULL REFERENCES tools(id),
  worker_id        INT         NOT NULL REFERENCES users(id),
  project_id       INT         REFERENCES projects(id),
  taken_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
  due_at           TIMESTAMPTZ NOT NULL,
  returned_at      TIMESTAMPTZ,
  latitude         DOUBLE PRECISION,
  longitude        DOUBLE PRECISION,
  return_photo     BYTEA,
  return_note      TEXT,
  overdue_notified BOOLEAN     NOT NULL DEFAULT false
);
-- Una herramienta solo puede tener un préstamo abierto
CREATE UNIQUE INDEX IF NOT EXISTS loans_one_open_per_tool ON loans(tool_id) WHERE returned_at IS NULL;

-- Proceso 2: materiales y movimientos
CREATE TABLE IF NOT EXISTS materials (
  id         SERIAL PRIMARY KEY,
  name       TEXT          NOT NULL,
  unit       TEXT          NOT NULL DEFAULT 'pieza',
  stock      NUMERIC(12,2) NOT NULL DEFAULT 0 CHECK (stock >= 0),
  min_stock  NUMERIC(12,2) NOT NULL DEFAULT 0 CHECK (min_stock >= 0),
  unit_cost  NUMERIC(12,2) NOT NULL DEFAULT 0 CHECK (unit_cost >= 0),
  updated_at TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS movements (
  id          SERIAL PRIMARY KEY,
  material_id INT           NOT NULL REFERENCES materials(id),
  project_id  INT           REFERENCES projects(id),
  user_id     INT           NOT NULL REFERENCES users(id),
  type        TEXT          NOT NULL CHECK (type IN ('IN', 'OUT')),
  quantity    NUMERIC(12,2) NOT NULL CHECK (quantity > 0),
  unit_cost   NUMERIC(12,2) NOT NULL,              -- costo al momento del movimiento
  note        TEXT,
  created_at  TIMESTAMPTZ   NOT NULL DEFAULT now()
);

-- Proceso 3: solicitudes de compra
CREATE TABLE IF NOT EXISTS purchase_requests (
  id            SERIAL PRIMARY KEY,
  requester_id  INT           NOT NULL REFERENCES users(id),
  material_id   INT           REFERENCES materials(id),
  project_id    INT           REFERENCES projects(id),
  description   TEXT          NOT NULL,
  quantity      NUMERIC(12,2) NOT NULL CHECK (quantity > 0),
  reason        TEXT,
  status        TEXT          NOT NULL DEFAULT 'PENDING'
                              CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
  reviewer_id   INT           REFERENCES users(id),
  reject_reason TEXT,
  created_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),
  reviewed_at   TIMESTAMPTZ
);
