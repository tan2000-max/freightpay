#!/usr/bin/env bash
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
secret_root="${TMPDIR:-/tmp}"
secret_dir="$(mktemp -d "${secret_root%/}/freightpay-render-smoke.XXXXXX")"

cleanup() {
  docker compose -f "$repo_root/compose.render.yml" down -v --remove-orphans >/dev/null 2>&1 || true
  rm -rf "$secret_dir"
}
trap cleanup EXIT

openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:3072 -out "$secret_dir/private.pem" 2>/dev/null
openssl pkey -in "$secret_dir/private.pem" -pubout -out "$secret_dir/public.pem" 2>/dev/null
export FREIGHTPAY_JWT_PRIVATE_KEY="$(<"$secret_dir/private.pem")"
export FREIGHTPAY_JWT_PUBLIC_KEY="$(<"$secret_dir/public.pem")"
export FREIGHTPAY_WEBHOOK_MASTER_KEY="$(openssl rand -base64 32)"
export FREIGHTPAY_BOOTSTRAP_PASSWORD="FreightPay!2026"

docker compose -f "$repo_root/compose.render.yml" up --build --wait --wait-timeout 240

base_url="http://localhost:10000"
app_container="$(docker compose -f "$repo_root/compose.render.yml" ps -q app)"
test "$(docker inspect --format '{{.Config.User}}' "$app_container")" = "freightpay"
echo "Checking readiness"
curl --fail --silent "$base_url/actuator/health/readiness" | jq -e '.status == "UP"' >/dev/null

echo "Checking SPA deep link"
shell="$(curl --fail --silent "$base_url/invoices/123")"
grep -q '<div id="root"></div>' <<<"$shell"
asset_path="$(sed -n 's/.*src="\([^"]*\/assets\/[^"]*\.js\)".*/\1/p' <<<"$shell" | head -1)"
test -n "$asset_path"
echo "Checking cache headers"
root_cache="$(curl --fail --silent --output /dev/null --dump-header - "$base_url/" | tr -d '\r' | grep -i '^cache-control:' || true)"
asset_cache="$(curl --fail --silent --output /dev/null --dump-header - "$base_url$asset_path" | tr -d '\r' | grep -i '^cache-control:' || true)"
echo "Root ${root_cache:-has no Cache-Control header}"
echo "Asset ${asset_cache:-has no Cache-Control header}"
grep -i -q '^cache-control: no-store' <<<"$root_cache"
grep -i -q '^cache-control: .*max-age=31536000.*immutable' <<<"$asset_cache"

echo "Checking GraphQL authentication"
graphql_status="$(curl --silent --output /dev/null --write-out '%{http_code}' "$base_url/graphql")"
test "$graphql_status" = "401"

echo "Checking seeded reviewer login"
curl --fail --silent \
  -H 'Content-Type: application/json' \
  -H 'Origin: http://localhost:10000' \
  --data '{"email":"admin@northstar.test","password":"FreightPay!2026"}' \
  "$base_url/auth/login" \
  | jq -e '.memberships | length == 1 and .[0].tenantName == "Northstar Logistics" and .[0].role == "AP_ADMIN"' \
  >/dev/null

echo "Render production image smoke test passed"
