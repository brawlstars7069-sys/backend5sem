-- V3__add_users_and_ownership.sql
-- Добавление учетных записей пользователей, ролей и принадлежности профилей игроков
-- с сохранением ранее накопленных данных

CREATE TABLE IF NOT EXISTS users (
    id BIGSERIAL PRIMARY KEY,
    username VARCHAR(100) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_users_role ON users(role);

-- Учетная запись администратора по умолчанию (логин: admin, пароль: admin123)
INSERT INTO users (username, password_hash, role)
SELECT 'admin', '$2a$10$W4PIoxZy.OKOO75iKudpQuFWx/Kx/VgE0K8nNyD2AbhlXO0ZkZEm2', 'ADMIN'
WHERE NOT EXISTS (SELECT 1 FROM users WHERE username = 'admin');

-- Добавляем ссылку на владельца (сначала nullable для корректного обновления существующей БД)
ALTER TABLE players ADD COLUMN IF NOT EXISTS owner_id BIGINT;

-- Переносим все ранее накопленные профили игроков во владение администратора
UPDATE players
SET owner_id = (SELECT id FROM users WHERE username = 'admin')
WHERE owner_id IS NULL;

-- Делаем связь обязательной и добавляем внешний ключ
ALTER TABLE players ALTER COLUMN owner_id SET NOT NULL;

ALTER TABLE players ADD CONSTRAINT fk_players_owner
    FOREIGN KEY (owner_id) REFERENCES users(id) ON DELETE RESTRICT;

CREATE INDEX IF NOT EXISTS idx_players_owner_id ON players(owner_id);
