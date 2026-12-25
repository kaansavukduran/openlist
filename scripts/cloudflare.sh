#!/usr/bin/env bash
# Deploy only a public, verified APK and its static landing page.
set -euo pipefail
: "${CLOUDFLARE_API_TOKEN:?}" "${CLOUDFLARE_ACCOUNT_ID:?}"
project="${PAGES_PROJECT:-openlist-apk}"
[[ "$project" =~ ^[a-z0-9-]+$ ]]
api="https://api.cloudflare.com/client/v4/accounts/$CLOUDFLARE_ACCOUNT_ID/pages/projects/$project"
auth="Authorization: Bearer $CLOUDFLARE_API_TOKEN"
status=$(curl -sS -H "$auth" -w '%{http_code}' -o build/project.json "$api")
if [ "$status" = 404 ]; then
  npx --yes wrangler@4 pages project create "$project" --production-branch main
elif [ "$status" != 200 ]; then
  echo "Cloudflare HTTP $status" >&2
  exit 1
fi
npx --yes wrangler@4 pages deploy build/pages --project-name "$project" --branch main
domain=$(curl -fsS -H "$auth" "$api" | python3 -c 'import json,sys; print(json.load(sys.stdin)["result"]["subdomain"])')
for wait in 5 10 20 30; do
  sleep "$wait"
  if curl -fsSL "https://$domain/OpenList.apk" -o build/cloudflare.apk && cmp build/OpenList.apk build/cloudflare.apk; then
    echo "https://$domain/OpenList.apk"
    exit 0
  fi
done
exit 1
