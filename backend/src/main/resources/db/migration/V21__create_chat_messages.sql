CREATE TABLE chat_conversations (
    id          BIGSERIAL PRIMARY KEY,
    customer_id BIGINT NOT NULL UNIQUE REFERENCES users(id),
    created_at  TIMESTAMPTZ NOT NULL,
    updated_at  TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_chat_conversations_updated
    ON chat_conversations(updated_at DESC);

CREATE TABLE chat_messages (
    id              BIGSERIAL PRIMARY KEY,
    conversation_id BIGINT NOT NULL REFERENCES chat_conversations(id) ON DELETE CASCADE,
    sender_id       BIGINT NOT NULL REFERENCES users(id),
    content         VARCHAR(2000) NOT NULL,
    message_type    VARCHAR(16) NOT NULL DEFAULT 'TEXT',
    product_id      BIGINT REFERENCES products(id),
    created_at      TIMESTAMPTZ NOT NULL,
    read_at         TIMESTAMPTZ,
    CONSTRAINT chk_chat_messages_product_type
        CHECK (
            (message_type = 'TEXT' AND product_id IS NULL)
            OR (message_type = 'PRODUCT' AND product_id IS NOT NULL)
        )
);

CREATE INDEX idx_chat_messages_conversation_created
    ON chat_messages(conversation_id, created_at, id);
CREATE INDEX idx_chat_messages_unread
    ON chat_messages(conversation_id, sender_id, read_at);
