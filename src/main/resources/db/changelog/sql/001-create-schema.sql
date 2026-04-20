--liquibase formatted sql

--changeset system:001-create-schema
CREATE SCHEMA IF NOT EXISTS vk_service;

--rollback DROP SCHEMA IF EXISTS vk_service;
