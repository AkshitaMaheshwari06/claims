-- Schema for the `postgres` profile, where Hibernate runs with ddl-auto=validate.
--
-- Checked in rather than generated at runtime because a schema that appears by surprise on
-- startup is a schema nobody has reviewed. Wire this into Flyway (add the dependency and set
-- spring.flyway.enabled=true) before any environment that keeps its data.

CREATE TABLE claim (
    id                    UUID           PRIMARY KEY,
    policy_number         VARCHAR(40)    NOT NULL,
    claimant_id           VARCHAR(64)    NOT NULL,
    claim_type            VARCHAR(20)    NOT NULL,
    incident_date         DATE           NOT NULL,
    description           VARCHAR(2000)  NOT NULL,
    location              VARCHAR(200)   NOT NULL,
    currency              CHAR(3)        NOT NULL,
    estimated_loss        NUMERIC(19, 2) NOT NULL,
    status                VARCHAR(20)    NOT NULL,
    reserve               NUMERIC(19, 2) NOT NULL,
    settlement_amount     NUMERIC(19, 2),
    assigned_officer_id   VARCHAR(64),
    outcome_reason        VARCHAR(2000),
    outstanding_question  VARCHAR(2000),
    submitted_at          TIMESTAMPTZ    NOT NULL,
    last_updated_at       TIMESTAMPTZ    NOT NULL,
    version               BIGINT         NOT NULL,
    CONSTRAINT chk_claim_reserve_non_negative CHECK (reserve >= 0),
    CONSTRAINT chk_claim_settlement_non_negative CHECK (settlement_amount IS NULL OR settlement_amount >= 0)
);

-- Matches the three real access patterns: my claims, my workload, the shared queue.
CREATE INDEX idx_claim_claimant ON claim (claimant_id, submitted_at DESC);
CREATE INDEX idx_claim_officer  ON claim (assigned_officer_id, status);
CREATE INDEX idx_claim_status   ON claim (status, submitted_at);

CREATE TABLE idempotency_key (
    idempotency_key VARCHAR(100) PRIMARY KEY,
    claim_id        UUID         NOT NULL REFERENCES claim (id),
    created_at      TIMESTAMPTZ  NOT NULL
);

CREATE TABLE outbox_event (
    id            BIGSERIAL      PRIMARY KEY,
    partition_key VARCHAR(64)    NOT NULL,
    event_type    VARCHAR(100)   NOT NULL,
    payload       VARCHAR(8000)  NOT NULL,
    occurred_at   TIMESTAMPTZ    NOT NULL,
    published_at  TIMESTAMPTZ
);

-- Partial index: the relay only ever asks for unpublished rows, and the published ones will
-- vastly outnumber them.
CREATE INDEX idx_outbox_unpublished ON outbox_event (id) WHERE published_at IS NULL;
