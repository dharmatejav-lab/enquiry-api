CREATE TABLE enquiries (
    id              UUID PRIMARY KEY,
    name            VARCHAR(100)  NOT NULL,
    email           VARCHAR(254)  NOT NULL,
    phone           VARCHAR(25),
    business_name   VARCHAR(120),
    service_type    VARCHAR(30)   NOT NULL,
    budget          VARCHAR(30)   NOT NULL,
    timeline        VARCHAR(30)   NOT NULL,
    message         VARCHAR(2000) NOT NULL,
    score           INTEGER       NOT NULL CHECK (score BETWEEN 0 AND 100),
    band            VARCHAR(10)   NOT NULL,
    score_breakdown JSONB         NOT NULL,
    flags           JSONB         NOT NULL,
    status          VARCHAR(10)   NOT NULL,
    idempotency_key VARCHAR(100),
    request_hash    VARCHAR(64)   NOT NULL,
    created_at      TIMESTAMPTZ   NOT NULL,
    updated_at      TIMESTAMPTZ   NOT NULL,
    version         INTEGER       NOT NULL,
    CONSTRAINT uq_enquiries_idempotency_key UNIQUE (idempotency_key)
);

CREATE INDEX idx_enquiries_status_created ON enquiries (status, created_at DESC);
CREATE INDEX idx_enquiries_score ON enquiries (score);

CREATE TABLE draft_replies (
    id         UUID PRIMARY KEY,
    enquiry_id UUID        NOT NULL REFERENCES enquiries (id) ON DELETE CASCADE,
    template   VARCHAR(10) NOT NULL,
    body       TEXT        NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_draft_replies_enquiry ON draft_replies (enquiry_id, created_at);
