-- Balance projection. The source of truth is the append-only ledger below (event-sourcing style,
-- Microservices Patterns 6.1): balance == SUM(ledger_entry.delta) per user, verifiable by replay.
CREATE TABLE wallet (
    user_id    VARCHAR(64) PRIMARY KEY,
    balance    INT         NOT NULL DEFAULT 0 CHECK (balance >= 0),
    version    BIGINT      NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE ledger_entry (
    id              UUID PRIMARY KEY,
    user_id         VARCHAR(64)  NOT NULL,
    delta           INT          NOT NULL CHECK (delta <> 0),
    type            VARCHAR(30)  NOT NULL,
    reference_id    VARCHAR(100),
    idempotency_key VARCHAR(150) NOT NULL UNIQUE,
    balance_after   INT          NOT NULL CHECK (balance_after >= 0),
    description     VARCHAR(200),
    actor_id        VARCHAR(64),
    created_at      TIMESTAMPTZ  NOT NULL
);
CREATE INDEX idx_ledger_user ON ledger_entry (user_id, created_at DESC);
CREATE INDEX idx_ledger_created ON ledger_entry (created_at);

-- the ledger is append-only: forbid UPDATE/DELETE at database level
CREATE OR REPLACE FUNCTION ledger_immutable() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'ledger_entry is append-only';
END;
$$ LANGUAGE plpgsql;
CREATE TRIGGER trg_ledger_immutable BEFORE UPDATE OR DELETE ON ledger_entry
    FOR EACH ROW EXECUTE FUNCTION ledger_immutable();

CREATE TABLE outbox (
    id           UUID PRIMARY KEY,
    topic        VARCHAR(100) NOT NULL,
    message_key  VARCHAR(100),
    payload      TEXT         NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL,
    published_at TIMESTAMPTZ
);
CREATE INDEX idx_outbox_unpublished ON outbox (created_at) WHERE published_at IS NULL;

CREATE TABLE processed_message (
    consumer     VARCHAR(100) NOT NULL,
    message_id   VARCHAR(100) NOT NULL,
    processed_at TIMESTAMPTZ  NOT NULL,
    PRIMARY KEY (consumer, message_id)
);
