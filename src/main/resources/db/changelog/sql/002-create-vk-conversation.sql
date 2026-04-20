--liquibase formatted sql

--changeset system:002-create-vk-conversation
CREATE TABLE IF NOT EXISTS vk_service.vk_conversation
(
    id         UUID        NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    peer_id    BIGINT      NOT NULL,
    status     VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    case_id    UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX idx_vk_conversation_peer_open
    ON vk_service.vk_conversation (peer_id)
    WHERE status = 'OPEN';

CREATE INDEX idx_vk_conversation_case ON vk_service.vk_conversation (case_id);

--rollback DROP TABLE IF EXISTS vk_service.vk_conversation;
