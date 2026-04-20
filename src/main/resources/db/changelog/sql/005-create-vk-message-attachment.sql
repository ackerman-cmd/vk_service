--liquibase formatted sql

--changeset system:005-create-vk-message-attachment
CREATE TABLE IF NOT EXISTS vk_service.vk_message_attachment
(
    id              UUID         NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    message_id      UUID         NOT NULL REFERENCES vk_service.vk_message (id) ON DELETE CASCADE,
    attachment_type VARCHAR(50)  NOT NULL,
    file_name       TEXT         NOT NULL,
    mime_type       VARCHAR(100) NOT NULL,
    s3_key          TEXT         NOT NULL,
    s3_url          TEXT         NOT NULL,
    original_url    TEXT,
    file_size       BIGINT,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_vk_msg_attachment_message ON vk_service.vk_message_attachment (message_id);

--rollback DROP TABLE IF EXISTS vk_service.vk_message_attachment;
