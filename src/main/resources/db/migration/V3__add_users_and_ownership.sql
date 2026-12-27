-- V3__add_users_and_ownership.sql
-- Добавление учётных записей пользователей, ролей, принадлежности профилей игроков
-- и регистронезависимой уникальности никнеймов и имён компьютеров
-- с сохранением ранее накопленных данных

CREATE TABLE IF NOT EXISTS users (
    id BIGSERIAL PRIMARY KEY,
    username VARCHAR(100) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_users_role ON users(role);

-- Связь с владельцем допускает NULL для ранее созданных профилей игроков:
-- старые записи сохраняются, закрыты от обычных пользователей и доступны администратору
-- (который может привязать их к конкретным учётным записям).
ALTER TABLE players ADD COLUMN IF NOT EXISTS owner_id BIGINT;

ALTER TABLE players ADD CONSTRAINT fk_players_owner
    FOREIGN KEY (owner_id) REFERENCES users(id) ON DELETE RESTRICT;

CREATE INDEX IF NOT EXISTS idx_players_owner_id ON players(owner_id);

-- Регистронезависимая уникальность никнеймов игроков на уровне БД
ALTER TABLE players ADD COLUMN IF NOT EXISTS nickname_normalized VARCHAR(100);

UPDATE players
SET nickname_normalized = LOWER(TRIM(nickname))
WHERE nickname_normalized IS NULL;

ALTER TABLE players ALTER COLUMN nickname_normalized SET NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_players_nickname_normalized ON players(nickname_normalized);

-- Регистронезависимая уникальность имён компьютеров на уровне БД
ALTER TABLE computers ADD COLUMN IF NOT EXISTS name_normalized VARCHAR(100);

UPDATE computers
SET name_normalized = LOWER(TRIM(name))
WHERE name_normalized IS NULL;

ALTER TABLE computers ALTER COLUMN name_normalized SET NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_computers_name_normalized ON computers(name_normalized);
