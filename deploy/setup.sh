#!/bin/bash
# Сервер «Семсовета»: установка и обновление на VPS Планово (Ubuntu 24.04) — по образцу deploy/setup.sh Персоналки.
#
# Запускает выкладка (.github/workflows/deploy.yml) от root перед каждой новой версией; повторный запуск ничего не
# ломает. Ставит рядом с Планово и Персоналкой, но отдельно от них (architecture.md п. 6): пользователь semsovet,
# база semsovet в том же PostgreSQL 16, служба semsovet.service на 127.0.0.1:8100, поддомен в том же Caddy.
# Планово и Персоналка не трогаются: ни их службы и базы, ни брандмауэр, ни их блоки в Caddy — блок «Семсовета»
# лежит своим файлом /etc/caddy/sites/semsovet.caddy, в Caddyfile только строка import (её же пишет setup.sh Планово).
# Пароль базы создаётся здесь и хранится только на сервере (/etc/semsovet/db-password).
#
# SEMSOVET_TEST=1 — проверка в CI на чистой Ubuntu: свой сертификат Caddy вместо Let's Encrypt.
set -euo pipefail
DOMAIN=${SEMSOVET_DOMAIN:-semsovet.planovo-app.ru}
TEST=${SEMSOVET_TEST:-0}
PORT=8100   # Планово — 8080, Персоналка — 8090
HERE=$(cd "$(dirname "$0")" && pwd)
export DEBIAN_FRONTEND=noninteractive
cd /tmp

step() { echo "== $*"; }

step "Пакеты"
# Планово их уже поставил — тогда apt не трогаем. Выкладка Планово или автообновление могут держать apt — ждём.
# age и python3 — ночные копии базы (backup.sh).
PACKAGES=(postgresql openjdk-21-jre-headless caddy curl openssl age python3)
MISSING=()
for p in "${PACKAGES[@]}"; do dpkg -s "$p" >/dev/null 2>&1 || MISSING+=("$p"); done
if [ ${#MISSING[@]} -gt 0 ]; then
  echo "Ставлю: ${MISSING[*]}"
  apt-get -o DPkg::Lock::Timeout=600 update -qq
  apt-get -o DPkg::Lock::Timeout=600 install -y -qq --no-install-recommends "${MISSING[@]}" >/dev/null
fi
JAVA=$(ls -d /usr/lib/jvm/java-21-openjdk-*/bin/java 2>/dev/null | head -1)
[ -x "$JAVA" ] || { echo "Нет Java 21 в /usr/lib/jvm" >&2; exit 1; }

step "Пользователь и папки"
id -u semsovet >/dev/null 2>&1 || useradd --system --no-create-home --home-dir /opt/semsovet --shell /usr/sbin/nologin semsovet
install -d -m 755 /opt/semsovet /opt/semsovet/releases /opt/semsovet/bin
install -d -m 750 -o root -g semsovet /etc/semsovet
# Служба запускает Java 21 по этой ссылке, а не /usr/bin/java: та может указывать на другую версию.
ln -sfn "$JAVA" /opt/semsovet/java

step "База PostgreSQL"
systemctl enable --now postgresql >/dev/null 2>&1
for _ in $(seq 1 30); do runuser -u postgres -- pg_isready -q && break; sleep 1; done
PASS_FILE=/etc/semsovet/db-password
if [ ! -s "$PASS_FILE" ]; then (umask 077; openssl rand -hex 24 > "$PASS_FILE"); fi
DB_PASSWORD=$(cat "$PASS_FILE")
runuser -u postgres -- psql -qtA -v ON_ERROR_STOP=1 -v pass="$DB_PASSWORD" >/dev/null <<'SQL'
SELECT 'CREATE ROLE semsovet LOGIN' WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'semsovet') \gexec
ALTER ROLE semsovet PASSWORD :'pass';
SELECT 'CREATE DATABASE semsovet OWNER semsovet ENCODING ''UTF8'' TEMPLATE template0' WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'semsovet') \gexec
-- Только роль semsovet подключается к базе semsovet. В чужих базах прав у неё нет: таблицы Планово и Персоналки ей не видны.
REVOKE ALL ON DATABASE semsovet FROM PUBLIC;
SQL

step "Почта"
# Ящик Планово на Mail.ru, как у Персоналки (architecture.md п. 6): адрес, пароль приложения и SMTP — из настроек
# Планово на этом же сервере (/etc/planovo/ops.env, только root; его пишет выкладка Планово). Своих секретов почты
# у «Семсовета» нет. Письма — коды входа (шаг 1.7) и ночные копии базы; администратор — ALERT_EMAIL Планово.
# Пароль Планово пускает только по SMTP, а чистке копий старше 30 дней нужен IMAP (07.12.2026 первая копия упала:
# «Application password is REQUIRED»). У Персоналки для того же ящика свой пароль приложения с полным доступом
# (SMTP и IMAP; её PROGRESS, шаг 2.14) — если он есть на сервере для того же адреса, берём его; файл только читаем.
read_env() {  # read_env файл ИМЯ — значение строки ИМЯ="…" без исполнения файла
  [ -r "$1" ] || return 0
  sed -n "s/^$2=\"\(.*\)\"\$/\1/p; s/^$2=\([^\"]*\)\$/\1/p" "$1" | tail -1
}
OPS=${SEMSOVET_PLANOVO_OPS:-/etc/planovo/ops.env}
clean() { printf '%s' "$1" | tr -d '[:space:]'; }
MAIL_USER=$(clean "$(read_env "$OPS" MAIL_USER)")
MAIL_PASSWORD=$(clean "$(read_env "$OPS" MAIL_PASSWORD)")
SMTP_HOST=$(clean "$(read_env "$OPS" SMTP_HOST)")
SMTP_PORT=$(clean "$(read_env "$OPS" SMTP_PORT)")
SMTP_TLS=$(clean "$(read_env "$OPS" SMTP_TLS)")
ADMIN_EMAIL=$(clean "$(read_env "$OPS" ALERT_EMAIL)")
TRENER_ENV=${SEMSOVET_PERSONALKA_ENV:-/etc/trener/trener.env}
MAIL_SOURCE="пароль Планово, без IMAP"
if [ -n "$MAIL_USER" ] && [ "$(clean "$(read_env "$TRENER_ENV" TRENER_SMTP_USER)")" = "$MAIL_USER" ]; then
  FULL=$(clean "$(read_env "$TRENER_ENV" TRENER_SMTP_PASSWORD)")
  if [ -n "$FULL" ]; then MAIL_PASSWORD=$FULL; MAIL_SOURCE="пароль Персоналки, SMTP и IMAP"; fi
fi
if [ -n "$MAIL_USER" ] && [ -n "$MAIL_PASSWORD" ]; then
  SMTP_HOST=${SMTP_HOST:-smtp.mail.ru}
  MAIL_STATE="ящик $SMTP_HOST ($(printf '%s' "$MAIL_USER" | sed 's/^\(..\)[^@]*/\1***/'), $MAIL_SOURCE)"
else
  SMTP_HOST=""
  MAIL_STATE="НЕ настроена — нет ящика в $OPS"
  echo "ВНИМАНИЕ: нет ящика (MAIL_USER и MAIL_PASSWORD в $OPS) — письма не уходят" >&2
fi

step "Ключи пушей"
# Тихие пуши (шаг 1.9б): ключ сервисного аккаунта Firebase — Android, ключ APNs (.p8) — iPhone. Выкладка привозит
# их из секретов GitHub (FCM_SERVICE_ACCOUNT, APNS_KEY, APNS_KEY_ID) файлом SEMSOVET_PUSH_ENV: строки ИМЯ=значение,
# ключи — base64 одной строкой. Здесь они ложатся файлами в /etc/semsovet (читают root и служба), сам файл удаляется.
# Ключа нет или он негодный — сервер работает без пушей (телефоны узнают о новом при открытии), выкладка идёт дальше.
# Запуск без SEMSOVET_PUSH_ENV (руками на сервере) прежние ключи не трогает.
FCM_FILE=/etc/semsovet/fcm.json
APNS_FILE=/etc/semsovet/apns.p8
APNS_KEY_ID=$(read_env /etc/semsovet/semsovet.env SEMSOVET_APNS_KEY_ID)
APNS_TEAM_ID=$(read_env /etc/semsovet/semsovet.env SEMSOVET_APNS_TEAM_ID)
PUSH_ENV=${SEMSOVET_PUSH_ENV:-}
if [ -n "$PUSH_ENV" ]; then
  FCM_B64=$(clean "$(read_env "$PUSH_ENV" FCM_SERVICE_ACCOUNT_B64)")
  APNS_B64=$(clean "$(read_env "$PUSH_ENV" APNS_KEY_B64)")
  APNS_KEY_ID=$(clean "$(read_env "$PUSH_ENV" APNS_KEY_ID)")
  APNS_TEAM_ID=$(clean "$(read_env "$PUSH_ENV" APNS_TEAM_ID)")
  rm -f "$PUSH_ENV"
  ( umask 077
    if [ -n "$FCM_B64" ] && printf '%s' "$FCM_B64" | base64 -d > "$FCM_FILE.new" 2>/dev/null \
      && python3 -I -c 'import json, sys
k = json.load(open(sys.argv[1]))
assert k.get("type") == "service_account" and all(k.get(f) for f in ("project_id", "private_key", "client_email"))' "$FCM_FILE.new" 2>/dev/null; then
      install -m 640 -o root -g semsovet "$FCM_FILE.new" "$FCM_FILE"
    else
      rm -f "$FCM_FILE"
      [ -z "$FCM_B64" ] || echo "ВНИМАНИЕ: FCM_SERVICE_ACCOUNT — не ключ сервисного аккаунта Firebase; пушей на Android не будет" >&2
    fi
    rm -f "$FCM_FILE.new"
    if [ -n "$APNS_B64" ] && [[ "$APNS_KEY_ID" =~ ^[A-Z0-9]{10}$ && "$APNS_TEAM_ID" =~ ^[A-Z0-9]{10}$ ]] \
      && printf '%s' "$APNS_B64" | base64 -d > "$APNS_FILE.new" 2>/dev/null \
      && grep -q -- '-----BEGIN PRIVATE KEY-----' "$APNS_FILE.new"; then
      install -m 640 -o root -g semsovet "$APNS_FILE.new" "$APNS_FILE"
    else
      rm -f "$APNS_FILE"
      [ -z "$APNS_B64" ] || echo "ВНИМАНИЕ: APNS_KEY — не ключ .p8 из Apple Developer (или неверные APNS_KEY_ID, номер команды); пушей на iPhone не будет" >&2
    fi
    rm -f "$APNS_FILE.new" )
fi
[ -s "$FCM_FILE" ] && FCM_PATH=$FCM_FILE || FCM_PATH=""
[ -s "$APNS_FILE" ] && APNS_PATH=$APNS_FILE || APNS_PATH=""
on_apns() { [ -n "$APNS_PATH" ] && printf '%s' "$1"; }
PUSH_STATE="Android $([ -n "$FCM_PATH" ] && echo да || echo нет), iPhone $([ -n "$APNS_PATH" ] && echo да || echo нет)"

step "Настройки сервера"
# Строка для EnvironmentFile systemd: значение в кавычках, без кавычек, обратной косой черты и переводов строки внутри.
env_line() {
  if [[ "$2" == *[\"\\]* || "$2" == *$'\n'* ]]; then echo "Недопустимый символ в $1" >&2; exit 1; fi
  printf '%s="%s"\n' "$1" "$2"
}
on_mail() { [ -n "$SMTP_HOST" ] && printf '%s' "$1"; }
{
  env_line SEMSOVET_DB_URL "jdbc:postgresql://127.0.0.1:5432/semsovet"
  env_line SEMSOVET_DB_USER semsovet
  env_line SEMSOVET_DB_PASSWORD "$DB_PASSWORD"
  env_line SEMSOVET_DOMAIN "$DOMAIN"
  env_line SEMSOVET_HOST 127.0.0.1
  env_line SEMSOVET_PORT "$PORT"
  env_line SEMSOVET_SMTP_HOST "$SMTP_HOST"
  env_line SEMSOVET_SMTP_PORT "$(on_mail "$SMTP_PORT")"
  env_line SEMSOVET_SMTP_TLS "$(on_mail "$SMTP_TLS")"
  env_line SEMSOVET_SMTP_USER "$(on_mail "$MAIL_USER")"
  env_line SEMSOVET_SMTP_PASSWORD "$(on_mail "$MAIL_PASSWORD")"
  env_line SEMSOVET_MAIL_FROM "$(on_mail "Семсовет <$MAIL_USER>")"
  env_line SEMSOVET_ADMIN_EMAIL "$ADMIN_EMAIL"
  env_line SEMSOVET_FCM_CREDENTIALS "$FCM_PATH"
  env_line SEMSOVET_APNS_KEY "$APNS_PATH"
  env_line SEMSOVET_APNS_KEY_ID "$(on_apns "$APNS_KEY_ID")"
  env_line SEMSOVET_APNS_TEAM_ID "$(on_apns "$APNS_TEAM_ID")"
} > /etc/semsovet/semsovet.env.new
install -m 640 -o root -g semsovet /etc/semsovet/semsovet.env.new /etc/semsovet/semsovet.env
rm -f /etc/semsovet/semsovet.env.new

step "Скрипты и службы"
install -m 755 "$HERE/server.sh" "$HERE/backup.sh" /opt/semsovet/bin/
# Открытый ключ age — не секрет; закрытого ключа на сервере нет.
install -m 644 "$HERE/backup_mail.py" "$HERE/backup.pub" "$HERE/watch.py" /opt/semsovet/bin/
install -m 644 "$HERE/semsovet.service" "$HERE/semsovet-alert.service" "$HERE/semsovet-backup.service" \
  "$HERE/semsovet-backup.timer" "$HERE/semsovet-watch.service" "$HERE/semsovet-watch.timer" \
  "$HERE/semsovet-watch-weekly.service" "$HERE/semsovet-watch-weekly.timer" /etc/systemd/system/
systemctl daemon-reload
# Первый запуск — из server.sh switch, когда jar уже на месте.
systemctl enable semsovet.service >/dev/null 2>&1
# Ночная копия базы в 03:50 по Тюмени (backup.sh); первую делает выкладка сразу после установки.
systemctl enable --now semsovet-backup.timer >/dev/null 2>&1
# Сторож сервера (шаг 1.6а): раз в 5 минут и сводка в воскресенье вечером; замеры — в /var/lib/semsovet/watch.
install -d -m 755 /var/lib/semsovet /var/lib/semsovet/watch
# Файлы семей (шаг 2.2): фото желаний, позже — сейф. Пишет только служба, читать другим нельзя.
install -d -m 750 -o semsovet -g semsovet /var/lib/semsovet/files
systemctl enable --now semsovet-watch.timer semsovet-watch-weekly.timer >/dev/null 2>&1

step "HTTPS (Caddy)"
install -d -m 755 /etc/caddy/sites
{
  echo "# Сервер «Семсовета» (кладёт deploy/setup.sh из репозитория semsovet). Сертификат Caddy выпускает сам."
  echo "$DOMAIN {"
  [ "$TEST" = 1 ] && echo "	tls internal"
  cat <<EOF
	encode gzip
	reverse_proxy 127.0.0.1:$PORT
}
EOF
} > /etc/caddy/sites/semsovet.caddy.new
mv /etc/caddy/sites/semsovet.caddy.new /etc/caddy/sites/semsovet.caddy
IMPORT='import /etc/caddy/sites/*.caddy'
CADDYFILE=/etc/caddy/Caddyfile
if ! grep -qxF "$IMPORT" "$CADDYFILE" 2>/dev/null; then
  printf '\n# Сайты других приложений на этом сервере — каждый своим файлом.\n%s\n' "$IMPORT" >> "$CADDYFILE"
fi
caddy validate --config "$CADDYFILE" --adapter caddyfile >/dev/null 2>&1 || {
  caddy validate --config "$CADDYFILE" --adapter caddyfile
  exit 1
}
systemctl enable caddy >/dev/null 2>&1
systemctl reload caddy 2>/dev/null || systemctl restart caddy

step "Готово"
# Итог — одной строкой (выкладка показывает её в итогах сборки), без паролей и полных адресов.
SYSTEM=$(. /etc/os-release && echo "$PRETTY_NAME")
ALERT=$([ -x /usr/local/bin/planovo-alert ] && echo "через ящик Планово" || echo "НЕТ planovo-alert — только журнал")
MEM=$(free -m | awk '/^Mem:/ { print $7 }')
SWAP=$(free -m | awk '/^Swap:/ { print $2 }')
DISK=$(df -BG --output=avail / | tail -1 | tr -d ' G')
BACKUP=$(cut -f1-2 /var/lib/semsovet/backup-status 2>/dev/null | tr '\t' ' ' || true)
WATCH=$(systemctl is-active semsovet-watch.timer 2>/dev/null || true)
echo "ИТОГ: $SYSTEM; $DOMAIN → 127.0.0.1:$PORT; $("$JAVA" -version 2>&1 | head -1); $(runuser -u postgres -- psql -tAc 'SHOW server_version' | cut -d' ' -f1 | sed 's/^/PostgreSQL /'); письма о падениях — $ALERT; почта — $MAIL_STATE; пуши — $PUSH_STATE; администратор — $([ -n "$ADMIN_EMAIL" ] && printf '%s' "$ADMIN_EMAIL" | sed 's/^\(..\)[^@]*/\1***/' || echo 'НЕ задан'); копии — ключ $(head -c 12 "$HERE/backup.pub")…, последняя: ${BACKUP:-ещё не было}; сторож — $([ "$WATCH" = active ] && echo "включён" || echo "НЕ включён ($WATCH)"); свободно памяти $MEM МБ (подкачка $SWAP МБ), диска $DISK ГБ"
