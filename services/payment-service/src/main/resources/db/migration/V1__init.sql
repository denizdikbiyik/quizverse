CREATE TABLE credit_package (
    id            VARCHAR(40) PRIMARY KEY,
    name          VARCHAR(60) NOT NULL,
    credits       INT         NOT NULL CHECK (credits > 0),
    bonus_credits INT         NOT NULL DEFAULT 0 CHECK (bonus_credits >= 0),
    price_cents   INT         NOT NULL CHECK (price_cents > 0),
    currency      VARCHAR(3)  NOT NULL DEFAULT 'TRY',
    active        BOOLEAN     NOT NULL DEFAULT TRUE,
    sort_order    INT         NOT NULL DEFAULT 0
);

CREATE TABLE payment (
    id              UUID PRIMARY KEY,
    user_id         VARCHAR(64)  NOT NULL,
    package_id      VARCHAR(40)  NOT NULL REFERENCES credit_package (id),
    package_name    VARCHAR(60)  NOT NULL,
    credits         INT          NOT NULL,
    amount_cents    INT          NOT NULL,
    currency        VARCHAR(3)   NOT NULL,
    status          VARCHAR(20)  NOT NULL,
    provider        VARCHAR(20)  NOT NULL,
    provider_ref    VARCHAR(100),
    idempotency_key VARCHAR(100) NOT NULL,
    card_last4      VARCHAR(4),
    failure_reason  VARCHAR(100),
    created_at      TIMESTAMPTZ  NOT NULL,
    completed_at    TIMESTAMPTZ,
    version         BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT ux_payment_idempotency UNIQUE (user_id, idempotency_key)
);
CREATE INDEX idx_payment_user ON payment (user_id, created_at DESC);
CREATE INDEX idx_payment_created ON payment (created_at);

INSERT INTO credit_package (id, name, credits, bonus_credits, price_cents, currency, sort_order) VALUES
    ('tekli', 'Tek Kredi', 1, 0, 1990, 'TRY', 1),
    ('baslangic', 'Başlangıç Paketi', 5, 0, 7990, 'TRY', 2),
    ('populer', 'Popüler Paket', 15, 2, 19990, 'TRY', 3),
    ('mega', 'Mega Paket', 40, 8, 44990, 'TRY', 4);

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
