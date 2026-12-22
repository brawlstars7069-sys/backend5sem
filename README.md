# Компьютерный клуб «Zombie Playa» — Backend

[![CI](https://github.com/brawlstars7069-sys/backend5sem/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/brawlstars7069-sys/backend5sem/actions/workflows/ci.yml)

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

## Требования к окружению

Для запуска собранного приложения:
- **Java 21** (JRE или JDK 21+)
- **PostgreSQL 18** (локально или через Docker / Docker Compose)

Дополнительно для сборки из исходного кода и запуска всех тестов:
- **Maven 3.9+**
- **Docker** (для запуска интеграционных тестов с Testcontainers PostgreSQL 18)

---

## Запуск приложения из собранного JAR-файла

1. Запустите PostgreSQL 18 (например, с помощью `docker-compose.yml` из репозитория):
   ```bash
   docker compose up -d
   ```
   По умолчанию приложение подключается к базе `jdbc:postgresql://localhost:5432/zombie_playa` под пользователем `postgres` с паролем `postgres`.

2. Скачайте и распакуйте артефакт `zombie-playa-jar` (`zombie-playa-1.0-SNAPSHOT.jar`) из успешного запуска GitHub Actions или соберите JAR локально:
   ```bash
   mvn clean package -DskipTests
   ```
   (при локальной сборке файл окажется в `target/zombie-playa-1.0-SNAPSHOT.jar`).

3. Запустите приложение из JAR-файла:
   ```bash
   java -jar zombie-playa-1.0-SNAPSHOT.jar
   ```
   При необходимости параметры подключения к БД можно переопределить аргументами запуска или переменными окружения (`SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`):
   ```bash
   java -jar zombie-playa-1.0-SNAPSHOT.jar \
     --spring.datasource.url=jdbc:postgresql://localhost:5432/zombie_playa \
     --spring.datasource.username=postgres \
     --spring.datasource.password=postgres
   ```
   При первом запуске Flyway автоматически применит все миграции (`V1`–`V3`).

4. Проверьте работу API (сервис слушает порт `8080`):
   ```bash
   curl http://localhost:8080/ping
   chmod +x requests.sh
   ./requests.sh
   ```

---

## Тестирование и CI/CD

- Юнит-тесты (без запуска Spring-контекста и Docker):
  ```bash
  mvn test
  ```
- Полная проверка (компиляция, юнит-тесты, интеграционные тесты с PostgreSQL 18 в Testcontainers и сборка JAR):
  ```bash
  mvn verify
  ```
- Конфигурация GitHub Actions хранится в `.github/workflows/ci.yml` и запускается при `push` и `pull_request` в ветку `main`.
