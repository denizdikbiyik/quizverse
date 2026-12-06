-- Local replica of published quizzes (incl. answer key), fed by quiz.events.
-- Lets users solve quizzes even when quiz-catalog-service is down (Microservices Patterns 3.4).
CREATE TABLE quiz_snapshot (
    quiz_id          VARCHAR(64) PRIMARY KEY,
    title            VARCHAR(200) NOT NULL,
    status           VARCHAR(20)  NOT NULL,
    duration_seconds INT          NOT NULL,
    credit_cost      INT          NOT NULL,
    max_score        NUMERIC(10, 2) NOT NULL,
    questions        TEXT         NOT NULL,
    updated_at       TIMESTAMPTZ  NOT NULL
);

CREATE TABLE attempt (
    id                 UUID PRIMARY KEY,
    user_id            VARCHAR(64)  NOT NULL,
    display_name       VARCHAR(100),
    quiz_id            VARCHAR(64)  NOT NULL,
    quiz_title         VARCHAR(200) NOT NULL,
    status             VARCHAR(20)  NOT NULL,
    credit_cost        INT          NOT NULL,
    duration_seconds   INT          NOT NULL,
    created_at         TIMESTAMPTZ  NOT NULL,
    started_at         TIMESTAMPTZ,
    deadline           TIMESTAMPTZ,
    submitted_at       TIMESTAMPTZ,
    questions          TEXT         NOT NULL,           -- frozen copy at start: grading is stable even if quiz is edited
    answers            TEXT         NOT NULL DEFAULT '{}',
    question_scores    TEXT,
    score              NUMERIC(10, 2),
    max_score          NUMERIC(10, 2) NOT NULL,
    correct_count      INT,
    time_taken_seconds INT,
    first_attempt      BOOLEAN,
    pending_review     BOOLEAN      NOT NULL DEFAULT FALSE,
    rejection_reason   VARCHAR(60),
    version            BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT chk_submitted_before_deadline CHECK (submitted_at IS NULL OR deadline IS NULL OR submitted_at <= deadline + interval '1 minute')
);

-- Semantic lock (Microservices Patterns 4.3): at most one PENDING/ACTIVE attempt per user and quiz.
CREATE UNIQUE INDEX ux_attempt_open ON attempt (user_id, quiz_id) WHERE status IN ('PENDING', 'ACTIVE');
CREATE INDEX idx_attempt_user ON attempt (user_id, created_at DESC);
CREATE INDEX idx_attempt_active_deadline ON attempt (deadline) WHERE status = 'ACTIVE';
CREATE INDEX idx_attempt_pending_review ON attempt (submitted_at) WHERE pending_review;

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
