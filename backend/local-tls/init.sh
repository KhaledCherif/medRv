#!/bin/sh
set -eu
umask 077
: "${LOCAL_TLS_PASSWORD:?Set LOCAL_TLS_PASSWORD}"
if [ "${#LOCAL_TLS_PASSWORD}" -lt 12 ]; then
  echo "LOCAL_TLS_PASSWORD must have at least 12 characters." >&2
  exit 1
fi
services="auth profile scheduling insurance appointment notification"
if [ -f /tls/.ready ]; then
  keytool -list -keystore /tls/truststore.p12 -storepass:env LOCAL_TLS_PASSWORD >/dev/null 2>&1 || { echo "Existing TLS truststore cannot be opened; check LOCAL_TLS_PASSWORD." >&2; exit 1; }
  for service in $services; do
    [ -f "/tls/$service.pem" ] && keytool -list -keystore "/tls/$service.p12" -storepass:env LOCAL_TLS_PASSWORD >/dev/null 2>&1 || { echo "Existing TLS files are incomplete or use a different password." >&2; exit 1; }
  done
  echo "Existing local TLS certificates verified."
else
  if [ -n "$(ls -A /tls)" ]; then
    echo "TLS volume is incomplete; preserve it and inspect it before retrying." >&2
    exit 1
  fi
mkdir /tls/.generating
keytool -importkeystore -srckeystore "$JAVA_HOME/lib/security/cacerts" -srcstorepass changeit -destkeystore /tls/.generating/truststore.p12 -deststoretype PKCS12 -deststorepass:env LOCAL_TLS_PASSWORD -noprompt >/dev/null 2>&1
for service in $services; do
  keytool -genkeypair -alias "$service" -keyalg RSA -keysize 2048 -storetype PKCS12 -keystore "/tls/.generating/$service.p12" -storepass:env LOCAL_TLS_PASSWORD -keypass:env LOCAL_TLS_PASSWORD -dname "CN=$service" -ext "SAN=dns:$service" -validity 365 -noprompt >/dev/null 2>&1
  keytool -exportcert -rfc -alias "$service" -keystore "/tls/.generating/$service.p12" -storepass:env LOCAL_TLS_PASSWORD -file "/tls/.generating/$service.pem" >/dev/null 2>&1
  keytool -importcert -noprompt -alias "medirdv-$service" -file "/tls/.generating/$service.pem" -keystore /tls/.generating/truststore.p12 -storepass:env LOCAL_TLS_PASSWORD >/dev/null 2>&1
 done
mv /tls/.generating/* /tls/
rmdir /tls/.generating
touch /tls/.ready
echo "Local TLS certificates created."
fi

# Add RabbitMQ TLS to existing installations without replacing their certificates.
if [ ! -f /tls/rabbitmq/.ready ]; then
  if [ -e /tls/rabbitmq ]; then
    echo "RabbitMQ TLS files are incomplete; inspect the TLS volume before retrying." >&2
    exit 1
  fi
  mkdir /tls/rabbitmq
  openssl req -x509 -newkey rsa:2048 -sha256 -nodes -days 365 \
    -keyout /tls/rabbitmq/server.key -out /tls/rabbitmq/server.pem \
    -subj "/CN=rabbitmq" -addext "subjectAltName=DNS:rabbitmq" >/dev/null 2>&1
  chown 0:101 /tls/rabbitmq/server.key
  chmod 750 /tls/rabbitmq
  chown 0:101 /tls/rabbitmq
  chmod 640 /tls/rabbitmq/server.key
  chmod 644 /tls/rabbitmq/server.pem
  keytool -importcert -noprompt -alias medirdv-rabbitmq -file /tls/rabbitmq/server.pem \
    -keystore /tls/truststore.p12 -storepass:env LOCAL_TLS_PASSWORD >/dev/null 2>&1
  touch /tls/rabbitmq/.ready
  echo "RabbitMQ TLS certificate created."
fi
[ -f /tls/rabbitmq/server.key ] && [ -f /tls/rabbitmq/server.pem ] && \
  keytool -list -alias medirdv-rabbitmq -keystore /tls/truststore.p12 -storepass:env LOCAL_TLS_PASSWORD >/dev/null 2>&1 || { echo "RabbitMQ TLS files are incomplete." >&2; exit 1; }
