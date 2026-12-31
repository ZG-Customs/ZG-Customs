#!/usr/bin/env bash
# Verify a fresh checkout with a disposable Compose project (no external services).
set -euo pipefail
cd "$(dirname "$0")/../.."

project="zg-customs-check-$(openssl rand -hex 8)"
tmp="$(mktemp -d)"
docker_test() {
  env -i PATH="$PATH" HOME="$HOME" APP_VERSION="$project" \
    DB_PORT=55433 API_PORT=18080 WEB_HTTP_PORT=18088 WEB_HTTPS_PORT=18443 \
    docker "$@"
}

compose() {
  # Only pass the generated environment and test overrides, never a developer's .env.
  docker_test compose -p "$project" -f compose.yaml --env-file "$tmp/.env" "$@"
}

cleanup() {
  local result=$?
  if [[ -f "$tmp/.env" ]]; then
    compose down -v || result=1
    for image in "zg-customs-backend:$project" "zg-customs-web:$project"; do
      if docker_test image inspect "$image" >/dev/null 2>&1; then
        docker_test image rm "$image" >/dev/null || result=1
      fi
    done
  fi
  rm -f "$tmp/.env" "$tmp/check.dump" "$tmp/expected" "$tmp/actual"
  rmdir "$tmp"
  exit "$result"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

case "$(docker_test context inspect --format '{{.Endpoints.docker.Host}}')" in
  unix://*) ;;
  *) echo "Use a local Docker Engine on a Unix socket." >&2; exit 1 ;;
esac

bash scripts/init-env.sh "$tmp/.env"
compose config --quiet
compose up -d --build --wait --wait-timeout 240

python3 - <<'PY'
import json
import socket
from urllib.request import urlopen

with socket.create_connection(("127.0.0.1", 55433), timeout=5):
    pass
with urlopen("http://127.0.0.1:18080/actuator/health/readiness", timeout=10) as response:
    assert json.load(response)["status"] == "UP"
with urlopen("http://127.0.0.1:18080/api/service-types", timeout=10) as response:
    assert len(json.load(response)) == 4
PY
python3 tests/deployment/smoke_web.py http://127.0.0.1:18088

pg() {
  compose exec -T postgres "$@"
}
for file in backend/src/main/resources/db/migration/V*__*.sql; do
  basename "$file"
done | LC_ALL=C sort > "$tmp/expected"
pg psql -X -U postgres -d zg_customs -At -v ON_ERROR_STOP=1 \
  -c 'SELECT script FROM flyway_schema_history WHERE success AND version IS NOT NULL' \
  | LC_ALL=C sort > "$tmp/actual"
diff -u "$tmp/expected" "$tmp/actual"
echo "Flyway migrations match the checkout."

pg pg_dump -U postgres -Fc -d zg_customs > "$tmp/check.dump"
pg createdb -U postgres -T template0 restore_check
pg pg_restore -U postgres --exit-on-error --no-owner --no-privileges \
  -d restore_check < "$tmp/check.dump"
catalog() {
  pg psql -X -U postgres -d "$1" -At -v ON_ERROR_STOP=1 \
    -c 'SELECT id, code, name, description FROM service_types ORDER BY id'
}
original="$(catalog zg_customs)"
restored="$(catalog restore_check)"
if [[ -z "$original" || "$original" != "$restored" ]]; then
  echo 'Restored catalog differs from the original.' >&2
  exit 1
fi
echo "Fresh installation and catalog restore passed."
