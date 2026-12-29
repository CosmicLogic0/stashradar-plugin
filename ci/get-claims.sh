#!/usr/bin/env bash
# Downloads the newest released GriefPrevention, WorldGuard and WorldEdit for one Minecraft version (only for the claims test).
# Usage: get-claims.sh <minecraft version> <plugins folder>
set -euo pipefail
for project in griefprevention worldedit worldguard; do
  curl -fsSL --retry 4 --retry-all-errors -G "https://api.modrinth.com/v2/project/$project/version" \
    --data-urlencode "game_versions=[\"$1\"]" --data-urlencode 'loaders=["paper","bukkit","spigot"]' -o "/tmp/$project.json"
  python3 -I - "/tmp/$project.json" > "/tmp/$project.txt" <<'PY'
import json, sys
found = [v for v in json.load(open(sys.argv[1])) if v['version_type'] == 'release'] or sys.exit('no released version')
f = next((f for f in found[0]['files'] if f['primary']), found[0]['files'][0])
print(found[0]['version_number'], f['url'], f['hashes']['sha512'])
PY
  read -r version url sha < "/tmp/$project.txt"
  echo "$project $version"
  curl -fsSL --retry 4 --retry-all-errors -o "$2/$project.jar" "$url"
  echo "$sha  $2/$project.jar" | sha512sum -c -
done
