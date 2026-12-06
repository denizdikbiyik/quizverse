CREATE TABLE season (
    id         BIGSERIAL PRIMARY KEY,
    label      VARCHAR(40)  NOT NULL,
    status     VARCHAR(10)  NOT NULL,
    started_at TIMESTAMPTZ  NOT NULL,
    closed_at  TIMESTAMPTZ
);
CREATE UNIQUE INDEX ux_season_single_open ON season (status) WHERE status = 'OPEN';
INSERT INTO season (label, status, started_at) VALUES ('Sezon 1', 'OPEN', now());

-- durable source of truth; Redis sorted sets are the fast ranking index rebuilt from here when needed
CREATE TABLE leaderboard_entry (
    season_id          BIGINT        NOT NULL REFERENCES season (id),
    quiz_id            VARCHAR(64)   NOT NULL,
    user_id            VARCHAR(64)   NOT NULL,
    attempt_id         VARCHAR(64)   NOT NULL UNIQUE,
    display_name       VARCHAR(100),
    quiz_title         VARCHAR(200),
    score              NUMERIC(10, 2) NOT NULL,
    max_score          NUMERIC(10, 2) NOT NULL,
    time_taken_seconds INT           NOT NULL,
    submitted_at       TIMESTAMPTZ   NOT NULL,
    PRIMARY KEY (season_id, quiz_id, user_id)
);
CREATE INDEX idx_entry_rank ON leaderboard_entry (season_id, quiz_id, score DESC, time_taken_seconds ASC, submitted_at ASC);

CREATE TABLE reward (
    id           UUID PRIMARY KEY,
    season_id    BIGINT       NOT NULL REFERENCES season (id),
    quiz_id      VARCHAR(64)  NOT NULL,
    quiz_title   VARCHAR(200),
    user_id      VARCHAR(64)  NOT NULL,
    display_name VARCHAR(100),
    rank         INT          NOT NULL CHECK (rank BETWEEN 1 AND 3),
    credits      INT          NOT NULL CHECK (credits > 0),
    created_at   TIMESTAMPTZ  NOT NULL,
    CONSTRAINT ux_reward_rank UNIQUE (season_id, quiz_id, rank)
);
CREATE INDEX idx_reward_user ON reward (user_id, created_at DESC);

CREATE TABLE user_name (
    user_id      VARCHAR(64) PRIMARY KEY,
    display_name VARCHAR(100) NOT NULL
);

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
