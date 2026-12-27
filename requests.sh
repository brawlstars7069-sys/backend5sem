#!/usr/bin/env bash
set -u

BASE_URL="${BASE_URL:-http://localhost:8080}"
ADMIN_USER="${ADMIN_USER:-admin}"
ADMIN_PASS="${ADMIN_PASS:?Укажите пароль администратора: ADMIN_PASS=... ./requests.sh}"
ADMIN_AUTH="${ADMIN_USER}:${ADMIN_PASS}"
SUFFIX="$(date +%s)"
ALICE_USER="alice_${SUFFIX}"
ALICE_PASS="alice123"
BOB_USER="bob_${SUFFIX}"
BOB_PASS="bob12345"

extract_id() {
  echo "$1" | grep -o '"id"[[:space:]]*:[[:space:]]*[0-9]\+' | head -n 1 | grep -o '[0-9]\+'
}

echo "=================================================================="
echo "  КОМПЬЮТЕРНЫЙ КЛУБ ZOMBIE PLAYA - ПРОВЕРКА API (ЗАДАНИЕ 4)"
echo "  (Spring Security, роли USER/ADMIN, владение ресурсами, БД)"
echo "=================================================================="

echo -e "\n=== 1. ПУБЛИЧНЫЕ ЭНДПОИНТЫ И ОТКАЗ 401 БЕЗ АВТОРИЗАЦИИ ==="
echo "--- 1.1 GET / (200 OK) ---"
curl -i -s "$BASE_URL/"

echo -e "\n\n--- 1.2 GET /ping (200 OK) ---"
curl -i -s "$BASE_URL/ping"

echo -e "\n\n--- 1.3 POST /ping (405 Method Not Allowed) ---"
curl -i -s -X POST "$BASE_URL/ping"

echo -e "\n\n--- 1.4 GET /api/computers без авторизации (401 Unauthorized) ---"
curl -i -s "$BASE_URL/api/computers"

echo -e "\n\n--- 1.5 GET /api/players без авторизации (401 Unauthorized) ---"
curl -i -s "$BASE_URL/api/players"

echo -e "\n\n--- 1.6 GET /api/auth/me с неверным паролем (401 Unauthorized) ---"
curl -i -s -u "${ADMIN_USER}:wrongpass" "$BASE_URL/api/auth/me"


echo -e "\n\n=== 2. РЕГИСТРАЦИЯ ПОЛЬЗОВАТЕЛЕЙ И ВХОД ==="
echo "--- 2.1 Регистрация пользователя ${ALICE_USER} (201 Created, роль USER) ---"
ALICE_REG=$(curl -s -X POST "$BASE_URL/api/auth/register" -H "Content-Type: application/json" \
  -d "{\"username\":\"${ALICE_USER}\",\"password\":\"${ALICE_PASS}\"}")
echo "$ALICE_REG"
ALICE_UID=$(extract_id "$ALICE_REG")

echo -e "\n--- 2.2 Повторная регистрация того же логина (409 Conflict) ---"
curl -i -s -X POST "$BASE_URL/api/auth/register" -H "Content-Type: application/json" \
  -d "{\"username\":\"${ALICE_USER}\",\"password\":\"otherpass123\"}"

echo -e "\n\n--- 2.3 Регистрация со слишком коротким паролем (400 Bad Request) ---"
curl -i -s -X POST "$BASE_URL/api/auth/register" -H "Content-Type: application/json" \
  -d "{\"username\":\"short_${SUFFIX}\",\"password\":\"123\"}"

echo -e "\n\n--- 2.4 Регистрация второго пользователя ${BOB_USER} (201 Created) ---"
curl -i -s -X POST "$BASE_URL/api/auth/register" -H "Content-Type: application/json" \
  -d "{\"username\":\"${BOB_USER}\",\"password\":\"${BOB_PASS}\"}"

echo -e "\n\n--- 2.5 GET /api/auth/me от лица ${ALICE_USER} (200 OK) ---"
curl -i -s -u "${ALICE_USER}:${ALICE_PASS}" "$BASE_URL/api/auth/me"

echo -e "\n\n--- 2.6 GET /api/auth/me от лица admin (200 OK, роль ADMIN) ---"
curl -i -s -u "$ADMIN_AUTH" "$BASE_URL/api/auth/me"


echo -e "\n\n=== 3. ОПЕРАЦИИ АДМИНИСТРАТОРА И ОТКАЗ 403 ДЛЯ USER ==="
echo "--- 3.1 USER пытается создать компьютер (403 Forbidden) ---"
curl -i -s -u "${ALICE_USER}:${ALICE_PASS}" -X POST "$BASE_URL/api/computers" \
  -H "Content-Type: application/json" \
  -d "{\"name\":\"HACK-PC-${SUFFIX}\",\"type\":\"STANDARD\",\"hourlyRate\":100.0}"

echo -e "\n\n--- 3.2 USER пытается открыть список всех пользователей /api/admin/users (403 Forbidden) ---"
curl -i -s -u "${ALICE_USER}:${ALICE_PASS}" "$BASE_URL/api/admin/users"

echo -e "\n\n--- 3.3 USER пытается повысить себе роль до ADMIN (403 Forbidden) ---"
curl -i -s -u "${ALICE_USER}:${ALICE_PASS}" -X PATCH "$BASE_URL/api/admin/users/${ALICE_UID}/role" \
  -H "Content-Type: application/json" -d '{"role":"ADMIN"}'

echo -e "\n\n--- 3.4 ADMIN просматривает список пользователей (200 OK) ---"
curl -i -s -u "$ADMIN_AUTH" "$BASE_URL/api/admin/users"

echo -e "\n\n--- 3.5 ADMIN создаёт 3 компьютера с IP-адресами и характеристиками (201 Created) ---"
OCTET=$(( (SUFFIX % 200) + 10 ))
PC1_JSON=$(curl -s -u "$ADMIN_AUTH" -X POST "$BASE_URL/api/computers" -H "Content-Type: application/json" \
  -d "{\"name\":\"STD-A-${SUFFIX}\",\"type\":\"STANDARD\",\"hourlyRate\":120.0,\"ipAddress\":\"10.10.1.${OCTET}\",\"specs\":\"RTX 4060, 144Hz, Core i5\"}")
echo "PC1: $PC1_JSON"
PC1_ID=$(extract_id "$PC1_JSON")

PC2_JSON=$(curl -s -u "$ADMIN_AUTH" -X POST "$BASE_URL/api/computers" -H "Content-Type: application/json" \
  -d "{\"name\":\"STD-B-${SUFFIX}\",\"type\":\"STANDARD\",\"hourlyRate\":130.0,\"ipAddress\":\"10.10.2.${OCTET}\",\"specs\":\"RTX 4070, 165Hz, Core i7\"}")
echo "PC2: $PC2_JSON"
PC2_ID=$(extract_id "$PC2_JSON")

PCVIP_JSON=$(curl -s -u "$ADMIN_AUTH" -X POST "$BASE_URL/api/computers" -H "Content-Type: application/json" \
  -d "{\"name\":\"VIP-A-${SUFFIX}\",\"type\":\"VIP\",\"hourlyRate\":300.0,\"ipAddress\":\"10.10.3.${OCTET}\",\"specs\":\"RTX 4090, 240Hz, Core i9\"}")
echo "PCVIP: $PCVIP_JSON"
PCVIP_ID=$(extract_id "$PCVIP_JSON")

echo -e "\n--- 3.5.1 ADMIN обновляет IP-адрес и характеристики PC1 (200 OK) ---"
curl -i -s -u "$ADMIN_AUTH" -X PUT "$BASE_URL/api/computers/${PC1_ID}" -H "Content-Type: application/json" \
  -d "{\"name\":\"STD-A-${SUFFIX}\",\"type\":\"STANDARD\",\"hourlyRate\":125.0,\"ipAddress\":\"10.10.4.${OCTET}\",\"specs\":\"RTX 4060 Ti, 165Hz, Core i5\"}"

echo -e "\n--- 3.6 USER пытается отправить компьютер на ТО (403 Forbidden) ---"
curl -i -s -u "${ALICE_USER}:${ALICE_PASS}" -X POST "$BASE_URL/api/computers/${PC2_ID}/maintenance"

echo -e "\n\n--- 3.7 ADMIN отправляет PC2 на ТО и возвращает в работу (200 OK) ---"
curl -i -s -u "$ADMIN_AUTH" -X POST "$BASE_URL/api/computers/${PC2_ID}/maintenance"
echo ""
curl -i -s -u "$ADMIN_AUTH" -X POST "$BASE_URL/api/computers/${PC2_ID}/complete-maintenance"


echo -e "\n\n=== 4. ПРИНАДЛЕЖНОСТЬ РЕСУРСОВ И ЗАЩИТА ОТ ДОСТУПА К ЧУЖИМ ДАННЫМ ==="
echo "--- 4.1 USER пытается создать VIP-профиль игрока (403 Forbidden) ---"
curl -i -s -u "${ALICE_USER}:${ALICE_PASS}" -X POST "$BASE_URL/api/players" \
  -H "Content-Type: application/json" \
  -d "{\"nickname\":\"VipTry_${SUFFIX}\",\"phone\":\"+79001${SUFFIX: -6}\",\"type\":\"VIP\"}"

echo -e "\n\n--- 4.2 Alice и Bob создают свои REGULAR-профили (201 Created) ---"
ALICE_P_JSON=$(curl -s -u "${ALICE_USER}:${ALICE_PASS}" -X POST "$BASE_URL/api/players" \
  -H "Content-Type: application/json" \
  -d "{\"nickname\":\"AliceNick_${SUFFIX}\",\"phone\":\"+7901${SUFFIX: -7}\",\"type\":\"REGULAR\"}")
echo "Alice player: $ALICE_P_JSON"
ALICE_PID=$(extract_id "$ALICE_P_JSON")

BOB_P_JSON=$(curl -s -u "${BOB_USER}:${BOB_PASS}" -X POST "$BASE_URL/api/players" \
  -H "Content-Type: application/json" \
  -d "{\"nickname\":\"BobNick_${SUFFIX}\",\"phone\":\"+7902${SUFFIX: -7}\",\"type\":\"REGULAR\"}")
echo "Bob player: $BOB_P_JSON"
BOB_PID=$(extract_id "$BOB_P_JSON")

echo -e "\n--- 4.3 GET /api/players от лица Alice (видит только свой профиль) ---"
curl -i -s -u "${ALICE_USER}:${ALICE_PASS}" "$BASE_URL/api/players"

echo -e "\n\n--- 4.4 Bob пытается прочитать, изменить и удалить профиль Alice (403 Forbidden) ---"
curl -i -s -u "${BOB_USER}:${BOB_PASS}" "$BASE_URL/api/players/${ALICE_PID}"
echo ""
curl -i -s -u "${BOB_USER}:${BOB_PASS}" -X PUT "$BASE_URL/api/players/${ALICE_PID}" \
  -H "Content-Type: application/json" \
  -d "{\"nickname\":\"Stolen_${SUFFIX}\",\"phone\":\"+7909${SUFFIX: -7}\",\"type\":\"REGULAR\"}"
echo ""
curl -i -s -u "${BOB_USER}:${BOB_PASS}" -X DELETE "$BASE_URL/api/players/${ALICE_PID}"

echo -e "\n\n--- 4.5 Bob пытается занять ПК, подставив чужой playerId (403 Forbidden) ---"
curl -i -s -u "${BOB_USER}:${BOB_PASS}" -X POST "$BASE_URL/api/computers/${PC1_ID}/occupy" \
  -H "Content-Type: application/json" -d "{\"playerId\":${ALICE_PID}}"


echo -e "\n\n=== 5. ДОМЕННЫЕ ОПЕРАЦИИ, ПЕРЕСАДКА (ТРАНЗАКЦИЯ) И МАСКИРОВАНИЕ ТЕЛЕФОНА ==="
echo "--- 5.1 Alice занимает PC1 своим профилем (200 OK) ---"
curl -i -s -u "${ALICE_USER}:${ALICE_PASS}" -X POST "$BASE_URL/api/computers/${PC1_ID}/occupy" \
  -H "Content-Type: application/json" -d "{\"playerId\":${ALICE_PID}}"

echo -e "\n\n--- 5.2 Bob просматривает PC1 (статус OCCUPIED, телефон Alice скрыт = null) ---"
curl -i -s -u "${BOB_USER}:${BOB_PASS}" "$BASE_URL/api/computers/${PC1_ID}"

echo -e "\n\n--- 5.3 Bob пытается освободить занятый Alice компьютер (403 Forbidden) ---"
curl -i -s -u "${BOB_USER}:${BOB_PASS}" -X POST "$BASE_URL/api/computers/${PC1_ID}/release"

echo -e "\n\n--- 5.4 Alice пересаживается с PC1 на PC2 (200 OK, атомарная транзакция) ---"
curl -i -s -u "${ALICE_USER}:${ALICE_PASS}" -X POST "$BASE_URL/api/computers/${PC1_ID}/transfer" \
  -H "Content-Type: application/json" \
  -d "{\"targetComputerId\":${PC2_ID},\"playerId\":${ALICE_PID}}"

echo -e "\n\n--- 5.5 Ошибка и откат: Alice (REGULAR) пытается пересесть на VIP ПК (409 Conflict) ---"
curl -i -s -u "${ALICE_USER}:${ALICE_PASS}" -X POST "$BASE_URL/api/computers/${PC2_ID}/transfer" \
  -H "Content-Type: application/json" \
  -d "{\"targetComputerId\":${PCVIP_ID},\"playerId\":${ALICE_PID}}"

echo -e "\n\n--- 5.6 Проверка целостности: удаление занятого ПК админом (409 Conflict) ---"
curl -i -s -u "$ADMIN_AUTH" -X DELETE "$BASE_URL/api/computers/${PC2_ID}"

echo -e "\n\n--- 5.7 Alice освобождает PC2 (200 OK) ---"
curl -i -s -u "${ALICE_USER}:${ALICE_PASS}" -X POST "$BASE_URL/api/computers/${PC2_ID}/release"


echo -e "\n\n=== 6. ВАЛИДАЦИЯ, 404 И ОЧИСТКА ТЕСТОВЫХ ДАННЫХ ==="
echo "--- 6.1 400 Bad Request: некорректный boolean-фильтр ---"
curl -i -s -u "$ADMIN_AUTH" "$BASE_URL/api/players?hasActiveComputers=qwerty"

echo -e "\n\n--- 6.2 404 Not Found: несуществующий компьютер ---"
curl -i -s -u "$ADMIN_AUTH" "$BASE_URL/api/computers/999999"

echo -e "\n\n--- 6.3 Удаление тестовых профилей и компьютеров (204 No Content) ---"
curl -i -s -u "${ALICE_USER}:${ALICE_PASS}" -X DELETE "$BASE_URL/api/players/${ALICE_PID}"
echo ""
curl -i -s -u "${BOB_USER}:${BOB_PASS}" -X DELETE "$BASE_URL/api/players/${BOB_PID}"
echo ""
curl -i -s -u "$ADMIN_AUTH" -X DELETE "$BASE_URL/api/computers/${PC1_ID}"
echo ""
curl -i -s -u "$ADMIN_AUTH" -X DELETE "$BASE_URL/api/computers/${PC2_ID}"
echo ""
curl -i -s -u "$ADMIN_AUTH" -X DELETE "$BASE_URL/api/computers/${PCVIP_ID}"

echo -e "\n\n=================================================================="
echo "   ПРОВЕРКА API ЗАВЕРШЕНА!"
echo "=================================================================="
