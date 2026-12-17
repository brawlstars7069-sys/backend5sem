# Компьютерный клуб «Zombie Playa» — Backend

**ФИО:** Пакалов Максим Александрович  
**Группа:** Б9124-02.03.01МО  
**Предметная область:** Компьютерный клуб «Zombie Playa»

---

## Описание

HTTP API компьютерного клуба «Zombie Playa» на Spring Boot, Spring Security, Spring Data JPA, Flyway и PostgreSQL 18.

### Модель доступа и роли

- **Аутентификация:** HTTP Basic Auth (stateless), пароли хранятся в БД в виде хешей BCrypt.
- **Регистрация:** `POST /api/auth/register` (уникальный логин без учёта регистра, назначается роль `USER`).
- **Учётная запись администратора по умолчанию** (создаётся миграцией `V3__add_users_and_ownership.sql`): `admin` / `admin123`.
- **Роль `USER`:**
  - Просмотр каталога компьютеров клуба (`GET /api/computers`, `GET /api/computers/{id}`); телефоны чужих игроков скрыты.
  - Создание, просмотр, редактирование и удаление **только своих** профилей игроков (`REGULAR`).
  - Занятие, пересадка и освобождение компьютеров **только для своих** профилей.
- **Роль `ADMIN`:**
  - Полное управление компьютерами (создание, изменение, удаление, отправка на ТО и завершение ТО).
  - Просмотр и управление всеми профилями игроков, включая назначение статуса `VIP`.
  - Управление учётными записями пользователей (`GET /api/admin/users`, `PATCH /api/admin/users/{id}/role`).

### Миграции Flyway

- `V1__initial_schema.sql` — таблицы `players` и `computers`, внешний ключ и индексы.
- `V2__add_hardware_specs_and_balance.sql` — поля `ip_address`, `specs`, `balance` и заполнение существующих записей.
- `V3__add_users_and_ownership.sql` — таблица `users`, администратор по умолчанию, добавление `owner_id` в `players` с привязкой ранее накопленных профилей.

---

## Запуск

### 1. PostgreSQL 18
```bash
docker compose up -d
```

### 2. Тесты
```bash
mvn clean test
```

### 3. Запуск сервиса
```bash
mvn spring-boot:run
```

### 4. Проверка API через curl
```bash
chmod +x requests.sh
./requests.sh
```
