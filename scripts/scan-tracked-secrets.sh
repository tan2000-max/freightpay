#!/usr/bin/env bash
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$repo_root"

development_webhook_key="ZGV2ZWxvcG1lbnQtb25seS1mcmVpZ2h0cGF5LWtleSE="
failed=0

while IFS= read -r -d '' file; do
  test -f "$file" || continue

  if LC_ALL=C grep -aE -- '-----BEGIN ([A-Z0-9]+ )?PRIVATE KEY-----' "$file" 2>/dev/null \
      | grep -F -v '\n...\n' \
      | grep -q .; then
    echo "Potential private key material in $file" >&2
    failed=1
  fi

  if LC_ALL=C grep -aE "FREIGHTPAY_WEBHOOK_MASTER_KEY[[:space:]]*[:=][[:space:]]*[\"']?[A-Za-z0-9+/]{40,}={0,2}" "$file" 2>/dev/null \
      | grep -F -v "$development_webhook_key" \
      | grep -F -v '${' \
      | grep -q .; then
    echo "Potential webhook master key in $file" >&2
    failed=1
  fi

  if LC_ALL=C grep -aE -o "postgres(ql)?://[^[:space:]\"'/:]+:[^[:space:]\"'@]+@[^[:space:]\"']+" "$file" 2>/dev/null \
      | grep -E -v '@(localhost|postgres|db\.internal|dpg\.example\.internal)(:|/|$)' \
      | grep -q .; then
    echo "Potential non-local PostgreSQL credential in $file" >&2
    failed=1
  fi
done < <(git ls-files -co --exclude-standard -z)

if ((failed != 0)); then
  exit 1
fi

echo "Tracked secret scan passed"
