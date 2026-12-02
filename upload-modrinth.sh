#!/usr/bin/env bash
# SpongeRend -> Modrinth multi-version uploader.
#
# Usage:
#   MODRINTH_TOKEN=... ./upload-modrinth.sh [all | <mc-version> ...]
#
# Requires: curl. Token: Modrinth -> account settings -> tokens (create scope: WRITE_VERSIONS).
# Each entry in the manifest below becomes ONE Modrinth version with its own game_versions
# (Modrinth rules: one file per version entry; several files only for identical game_versions).

set -euo pipefail

# Load MODRINTH_AUTH_KEY from .env next to this script (or from the environment).
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
[[ -f "$SCRIPT_DIR/.env" ]] && . "$SCRIPT_DIR/.env"
MODRINTH_TOKEN="${MODRINTH_AUTH_KEY:-${MODRINTH_TOKEN:-}}"

PROJECT_SLUG="spongerend"          # Modrinth project slug
FABRIC_API_PROJECT_ID="P7dR8mSH"   # required dependency: Fabric API
PROJECT_ID="BeUTUOmY"              # SpongeRend project id
JAR_DIR="${JAR_DIR:-mc/build/libs}"   # where collectJars puts the release jars
CHANGELOG_FILE="${CHANGELOG_FILE:-$SCRIPT_DIR/CHANGELOG.md}"

# manifest: <mc-version> <mod-version> <game_versions csv>
MANIFEST=(
  "1.20.1|1.3.0|1.20.1"
  "1.20.2|1.3.0|1.20.2"
  "1.20.3|1.3.0|1.20.3"
  "1.20.4|1.3.0|1.20.4"
  "1.21|1.3.0|1.21"
  "1.21.1|1.3.0|1.21.1"
  "1.21.2|1.3.0|1.21.2"
  "1.21.3|1.3.0|1.21.3"
  "1.21.4|1.3.0|1.21.4"
  "1.21.5|1.3.0|1.21.5"
  "1.21.6|1.3.0|1.21.6"
  "1.21.7|1.3.0|1.21.7"
  "1.21.8|1.3.0|1.21.8"
  "1.21.9|1.3.0|1.21.9"
  "1.21.10|1.3.0|1.21.10"
  "1.21.11|1.3.0|1.21.11"
  "26.1|1.3.0|26.1"
  "26.1.2|1.3.0|26.1.2"
  "26.2|1.3.0|26.2"
  "26.3|1.3.0|26.3"
)

[[ -n "$MODRINTH_TOKEN" ]] || { echo "Set MODRINTH_AUTH_KEY in .env (https://modrinth.com/settings/pats)"; exit 1; }

upload() {
  local mc="$1" modver="$2" game_versions="$3"
  local jar="$JAR_DIR/spongerend-mc${mc}-${modver}.jar"
  [[ -f "$jar" ]] || { echo "missing jar: $jar (build first: ./gradlew buildAndCollect)"; return 1; }

  local changelog="See CHANGELOG.md in the repository."
  [[ -f "$CHANGELOG_FILE" ]] && changelog=$(cat "$CHANGELOG_FILE")

  local data_file
  data_file=$(mktemp)
  python3 - "$PROJECT_ID" "$FABRIC_API_PROJECT_ID" "$modver" "$mc" "$game_versions" "$CHANGELOG_FILE" > "$data_file" <<'PYEOF'
import json, sys
project_id, fabric_api, modver, mc, game_versions, changelog_file = sys.argv[1:7]
changelog = "See CHANGELOG.md in the repository."
try:
    changelog = open(changelog_file, encoding="utf-8").read()
except OSError:
    pass
gv = [g.strip() for g in game_versions.split(",") if g.strip()]
data = {
    "name": f"SpongeRend {modver} (MC {mc})",
    "version_number": f"{modver}+mc{mc}",
    "changelog": changelog,
    "game_versions": gv,
    "version_type": "release",
    "loaders": ["fabric"],
    "featured": True,
    "project_id": project_id,
    "dependencies": [{"project_id": fabric_api, "dependency_type": "required"}],
    "file_parts": ["jar"],
}
sys.stdout.write(json.dumps(data))
PYEOF

  echo "== uploading $jar (game versions: $game_versions)"
  curl -sS -X POST "https://api.modrinth.com/v2/version" \
    -H "Authorization: ${MODRINTH_TOKEN}" \
    -F "data=@${data_file};type=application/json" \
    -F "jar=@${jar};type=application/x-java-archive"
  echo
  rm -f "$data_file"
}

requested="${1:-all}"
rc=0
for entry in "${MANIFEST[@]}"; do
  IFS='|' read -r mc modver gv <<< "$entry"
  if [[ "$requested" == "all" || "$requested" == "$mc" ]]; then
    upload "$mc" "$modver" "$gv" || rc=1
  fi
done
exit $rc
