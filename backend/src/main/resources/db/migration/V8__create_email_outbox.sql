-- Transactional outbox: an email to send is recorded in the same transaction as
-- the data it announces, then sent (and retried) by a scheduled dispatcher.
CREATE TABLE email_outbox (
    id               UUID           PRIMARY KEY,
    type             VARCHAR(50)    NOT NULL CHECK (type IN ('PURCHASE_CONFIRMATION')),
    order_id         UUID           NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    -- No email address stored: it is read when sending. Deleting an account
    -- deletes its pending emails (GDPR erasure)
    user_id          UUID           NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    gift_card_name   VARCHAR(100)   NOT NULL,
    amount           NUMERIC(10, 2) NOT NULL CHECK (amount > 0),
    status           VARCHAR(20)    NOT NULL CHECK (status IN ('PENDING', 'SENT', 'FAILED')),
    attempts         INT            NOT NULL DEFAULT 0 CHECK (attempts >= 0),
    next_attempt_at  TIMESTAMPTZ    NOT NULL,
    -- The exception type only: never a message, which may contain the address
    last_error       VARCHAR(100),
    created_at       TIMESTAMPTZ    NOT NULL,
    sent_at          TIMESTAMPTZ,

    -- One confirmation per gift card, even if it is enqueued twice
    CONSTRAINT uq_email_outbox_type_order UNIQUE (type, order_id)
);

-- The dispatcher only looks at due pending emails: a partial index stays small
CREATE INDEX idx_email_outbox_due ON email_outbox (next_attempt_at) WHERE status = 'PENDING';
-- Foreign keys are not indexed automatically (needed by the cascades)
CREATE INDEX idx_email_outbox_order_id ON email_outbox (order_id);
CREATE INDEX idx_email_outbox_user_id ON email_outbox (user_id);
