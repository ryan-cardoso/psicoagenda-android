#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
kotlinc app/src/main/java/br/com/psicoagenda/backup/BackupDigest.kt \
  scripts/ValidarIntegridadeCopia.kt -include-runtime -d "$out/integridade.jar"
java -jar "$out/integridade.jar"
