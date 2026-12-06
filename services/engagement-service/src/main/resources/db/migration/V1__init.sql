-- Engagement: daily streaks, badges, quiz ratings and question reports.

-- per-user activity projection, built from attempt.events
CREATE TABLE user_activity (
    user_id          VARCHAR(64) PRIMARY KEY,
    display_name     VARCHAR(100),
    current_streak   INT  NOT NULL DEFAULT 0,
    longest_streak   INT  NOT NULL DEFAULT 0,
    last_active_date DATE,
    completed_count  INT  NOT NULL DEFAULT 0,
    perfect_count    INT  NOT NULL DEFAULT 0
);

-- local replica of "which user completed which quiz" (rating is only allowed after completing)
CREATE TABLE completed_quiz (
    user_id      VARCHAR(64) NOT NULL,
    quiz_id      VARCHAR(64) NOT NULL,
    quiz_title   VARCHAR(200),
    attempt_id   VARCHAR(64) NOT NULL,
    completed_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (user_id, quiz_id)
);

CREATE TABLE user_badge (
    user_id   VARCHAR(64) NOT NULL,
    badge     VARCHAR(30) NOT NULL,
    earned_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (user_id, badge)
);

CREATE TABLE quiz_rating (
    user_id      VARCHAR(64)  NOT NULL,
    quiz_id      VARCHAR(64)  NOT NULL,
    display_name VARCHAR(100),
    stars        INT          NOT NULL CHECK (stars BETWEEN 1 AND 5),
    comment      VARCHAR(500),
    created_at   TIMESTAMPTZ  NOT NULL,
    updated_at   TIMESTAMPTZ  NOT NULL,
    PRIMARY KEY (user_id, quiz_id)
);
CREATE INDEX idx_rating_quiz ON quiz_rating (quiz_id, updated_at DESC);

CREATE TABLE question_report (
    id          UUID PRIMARY KEY,
    user_id     VARCHAR(64)  NOT NULL,
    quiz_id     VARCHAR(64)  NOT NULL,
    quiz_title  VARCHAR(200),
    question_id VARCHAR(64)  NOT NULL,
    reason      VARCHAR(20)  NOT NULL,
    comment     VARCHAR(500),
    status      VARCHAR(10)  NOT NULL,
    admin_note  VARCHAR(500),
    resolved_by VARCHAR(64),
    created_at  TIMESTAMPTZ  NOT NULL,
    resolved_at TIMESTAMPTZ
);
-- a user can have only one OPEN report per question
CREATE UNIQUE INDEX ux_report_open ON question_report (user_id, quiz_id, question_id) WHERE status = 'OPEN';
CREATE INDEX idx_report_status ON question_report (status, created_at DESC);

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
