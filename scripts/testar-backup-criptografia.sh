#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT
kotlinc app/src/main/java/br/com/psicoagenda/backup/PortableBackupCipher.kt \
  scripts/teste-local/TestarCriptografiaBackup.kt -include-runtime -d "$OUT/backup-tests.jar"
java -jar "$OUT/backup-tests.jar"
