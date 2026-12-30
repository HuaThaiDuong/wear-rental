-- =============================================================
-- V26: chat trực tiếp khách - cửa hàng (D18, từ PR #89). Thay cho V21__create_chat_messages.sql của nhánh cũ.
-- Mỗi khách một hội thoại. "Đã đọc" tính theo PHÍA (khách / cửa hàng), không theo từng nhân viên.
-- KHÔNG sửa file này sau khi đã merge.
-- =============================================================
CREATE TABLE chat_conversations (
    id                     BIGSERIAL    PRIMARY KEY,
    customer_id            BIGINT       NOT NULL UNIQUE REFERENCES users(id),
    customer_last_read_id  BIGINT       NOT NULL DEFAULT 0,   -- id tin mới nhất khách đã xem
    store_last_read_id     BIGINT       NOT NULL DEFAULT 0,   -- id tin mới nhất cửa hàng đã xem
    created_at             TIMESTAMPTZ  NOT NULL,
    updated_at             TIMESTAMPTZ  NOT NULL              -- giờ của tin mới nhất
);
CREATE INDEX idx_chat_conversations_updated ON chat_conversations (updated_at DESC, id DESC);

CREATE TABLE chat_messages (
    id               BIGSERIAL      PRIMARY KEY,
    conversation_id  BIGINT         NOT NULL REFERENCES chat_conversations(id) ON DELETE CASCADE,
    sender_id        BIGINT         NOT NULL REFERENCES users(id),
    from_store       BOOLEAN        NOT NULL,                 -- true: nhân viên/admin gửi
    content          VARCHAR(2000)  NOT NULL CHECK (btrim(content) <> ''),
    message_type     VARCHAR(16)    NOT NULL,
    product_id       BIGINT         REFERENCES products(id),  -- sản phẩm khách đính kèm
    created_at       TIMESTAMPTZ    NOT NULL,
    CONSTRAINT chat_messages_type_check CHECK (
        (message_type = 'TEXT' AND product_id IS NULL) OR
        (message_type = 'PRODUCT' AND product_id IS NOT NULL))
);
CREATE INDEX idx_chat_messages_conversation ON chat_messages (conversation_id, id);
