--liquibase formatted sql

--changeset system:003-create-vk-message
CREATE TABLE IF NOT EXISTS vk_service.vk_message
(
    id              UUID        NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    conversation_id UUID        NOT NULL REFERENCES vk_service.vk_conversation (id),
    direction       VARCHAR(20) NOT NULL,
    vk_message_id   BIGINT,
    from_id         BIGINT      NOT NULL,
    text            TEXT        NOT NULL DEFAULT '',
    status          VARCHAR(20) NOT NULL DEFAULT 'RECEIVED',
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_vk_message_conversation ON vk_service.vk_message (conversation_id);
CREATE INDEX idx_vk_message_vk_id ON vk_service.vk_message (vk_message_id);

--rollback DROP TABLE IF EXISTS vk_service.vk_message;
