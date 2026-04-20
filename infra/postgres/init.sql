CREATE SCHEMA IF NOT EXISTS vk_service;

GRANT ALL PRIVILEGES ON SCHEMA vk_service TO admin;

ALTER USER admin SET search_path TO vk_service;