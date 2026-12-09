-- SQLite schema untuk uji callback Himawari Print Bridge.
-- Callback endpoint juga membuat tabel/index otomatis.
CREATE TABLE IF NOT EXISTS print_events (
    event_id INTEGER PRIMARY KEY AUTOINCREMENT,
    callback_id TEXT,
    request_id TEXT,
    receipt_id TEXT NOT NULL,
    event_name TEXT NOT NULL,
    print_status TEXT NOT NULL,
    detail TEXT,
    printer_name TEXT,
    device_occurred_at TEXT,
    server_received_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_print_events_receipt ON print_events(receipt_id);
CREATE INDEX IF NOT EXISTS idx_print_events_request ON print_events(request_id);

CREATE UNIQUE INDEX IF NOT EXISTS idx_print_events_callback_id ON print_events(callback_id) WHERE callback_id IS NOT NULL;
