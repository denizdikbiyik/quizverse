CREATE TABLE user_profile (
    id            VARCHAR(64) PRIMARY KEY,           -- Keycloak subject
    email         VARCHAR(255),
    display_name  VARCHAR(100) NOT NULL,
    onboarded     BOOLEAN      NOT NULL DEFAULT FALSE,
    banned        BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at    TIMESTAMPTZ  NOT NULL,
    last_seen_at  TIMESTAMPTZ,
    version       BIGINT       NOT NULL DEFAULT 0
);
CREATE INDEX idx_user_profile_created ON user_profile (created_at);

CREATE TABLE user_interest (
    user_id VARCHAR(64) NOT NULL REFERENCES user_profile (id) ON DELETE CASCADE,
    tag     VARCHAR(50) NOT NULL,
    PRIMARY KEY (user_id, tag)
);

-- chassis: transactional outbox + idempotent consumer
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
