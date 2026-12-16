-- A payment attempt: created when the buyer clicks "Buy", before any payment.
-- The gift card itself (orders) is only created once Stripe confirms the payment.
CREATE TABLE checkouts (
    id                   UUID           PRIMARY KEY,
    -- SET NULL: deleting an account keeps the payment records, anonymized (GDPR)
    user_id              UUID           REFERENCES users (id) ON DELETE SET NULL,
    gift_card_id         BIGINT         NOT NULL REFERENCES gift_cards (id),
    -- The price shown to the buyer, frozen: a later price change does not affect it
    amount               NUMERIC(10, 2) NOT NULL CHECK (amount > 0),
    currency             VARCHAR(3)     NOT NULL CHECK (currency ~ '^[A-Z]{3}$'),
    -- Sent by the client: the same purchase intent never creates two checkouts
    idempotency_key      UUID           NOT NULL,
    status               VARCHAR(20)    NOT NULL CHECK (status IN ('PENDING', 'COMPLETED', 'EXPIRED')),
    stripe_session_id    VARCHAR(255),
    stripe_checkout_url  VARCHAR(2048),
    -- Filled once the payment is confirmed (webhook)
    order_id             UUID           REFERENCES orders (id) ON DELETE SET NULL,
    created_at           TIMESTAMPTZ    NOT NULL,
    completed_at         TIMESTAMPTZ,

    CONSTRAINT uq_checkouts_user_idempotency_key UNIQUE (user_id, idempotency_key),
    CONSTRAINT uq_checkouts_stripe_session_id UNIQUE (stripe_session_id),
    -- A completed checkout always points to the gift card it created
    CONSTRAINT ck_checkouts_completed_has_order
        CHECK (status <> 'COMPLETED' OR (order_id IS NOT NULL AND completed_at IS NOT NULL))
);

-- Foreign keys are not indexed automatically in PostgreSQL
CREATE INDEX idx_checkouts_user_id ON checkouts (user_id);
CREATE INDEX idx_checkouts_order_id ON checkouts (order_id);
