#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
kotlinc app/src/main/java/br/com/psicoagenda/backup/LocalBackupSelector.kt \
  scripts/ValidarRecuperacaoLocal.kt -include-runtime -d "$tmp/recuperacao.jar"
java -jar "$tmp/recuperacao.jar"
