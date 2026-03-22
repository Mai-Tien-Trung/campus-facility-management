CREATE TABLE email_logs (
    id         UUID         NOT NULL DEFAULT uuid_generate_v4(),
    recipient  VARCHAR(150) NOT NULL,
    subject    VARCHAR(255) NOT NULL,
    ref_id     UUID,
    ref_type   VARCHAR(10)  CHECK (ref_type IN ('borrow', 'auth')),
    status     VARCHAR(10)  NOT NULL DEFAULT 'pending'
                   CHECK (status IN ('pending', 'sent', 'failed')),
    error_msg  TEXT,
    sent_at    TIMESTAMPTZ,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    PRIMARY KEY (id)
);

-- Fast lookup for retry job
CREATE INDEX idx_email_logs_failed
    ON email_logs (status, created_at)
    WHERE status = 'failed';

COMMENT ON TABLE email_logs IS 'Log every email attempt — enables retry on failure';
