#!/bin/sh
set -eu
umask 077
test "$SPRING_PROFILES_ACTIVE" = dev
export SOFTHSM2_CONF=/tmp/token.conf
mkdir -p /tmp/token
printf 'directories.tokendir = /tmp/token\nobjectstore.backend = file\n' > "$SOFTHSM2_CONF"
export SOFTHSM2_LIB="$(find /usr/lib -name libsofthsm2.so | head -1)"
test -f "$SOFTHSM2_LIB"
export SOFTHSM2_PIN="$(cat /run/secrets/pin)"
export PKI_SCRAPE_TOKEN="$(cat /run/secrets/scrape_token)"
export DB_PASSWORD="$(cat /run/secrets/db_password)"
export JWT_SECRET="$(cat /run/secrets/jwt)"
export BOOTSTRAP_ADMIN_PASSWORD="$(cat /run/secrets/admin)"
softhsm2-util --init-token --free --label Disposable --so-pin "$(cat /proc/sys/kernel/random/uuid)" --pin "$SOFTHSM2_PIN"
exec java -jar /srv/ca.jar
