-- Clave unica por fecha local y tipo de evento: es lo que impide que un
-- reinicio duplique avisos.
CREATE TABLE IF NOT EXISTS reminders (
    local_date   TEXT    NOT NULL,
    event_type   TEXT    NOT NULL,
    state        TEXT    NOT NULL,
    scheduled_at TEXT    NOT NULL,
    notified_at  TEXT,
    confirmed_at TEXT,
    verified_at  TEXT,
    notify_count INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY (local_date, event_type)
);

-- Suspension de avisos por vacaciones, festivos, enfermedad o cambio de jornada.
CREATE TABLE IF NOT EXISTS pauses (
    start_date TEXT NOT NULL,
    end_date   TEXT NOT NULL,
    reason     TEXT,
    created_at TEXT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_pauses_range ON pauses (start_date, end_date);

-- Estado interno no sensible (por ejemplo el offset de updates de Telegram).
CREATE TABLE IF NOT EXISTS settings (
    key   TEXT PRIMARY KEY,
    value TEXT
);

-- Bitacora de reautenticaciones del portal, para medir cuanto aguanta la
-- sesion. Solo hora y nota propia: nunca credenciales ni cookies.
CREATE TABLE IF NOT EXISTS session_events (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    happened_at TEXT NOT NULL,
    note        TEXT
);
