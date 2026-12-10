#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
javac -encoding UTF-8 -d "$WORK" \
  "$ROOT"/tools/tests/stubs/android/content/res/AssetManager.java \
  "$ROOT"/tools/tests/stubs/android/content/Context.java \
  "$ROOT"/app/src/main/java/com/x/keeyx/core/*.java \
  "$ROOT"/tools/tests/PlaybackQueueSmoke.java \
  "$ROOT"/tools/tests/SaveInspectorSmoke.java \
  "$ROOT"/tools/tests/SaveWorkspaceSmoke.java \
  "$ROOT"/tools/tests/UjiKatalog.java
java -cp "$WORK" UjiKatalog \
  "$ROOT"/app/src/main/assets/catalog/katalog.json \
  "$ROOT"/tools/tests/catalog-corpus.json
java -cp "$WORK" PlaybackQueueSmoke
java -cp "$WORK" SaveInspectorSmoke
java -cp "$WORK" SaveWorkspaceSmoke
