#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
bash scripts/testar-v08-sem-android.sh
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
kotlinc app/src/main/java/br/com/psicoagenda/notify/ReminderTime.kt \
  app/src/main/java/br/com/psicoagenda/notify/ReminderPlan.kt \
  scripts/ValidarPlanoLembretes.kt -include-runtime -d "$out/lembretes.jar"
java -jar "$out/lembretes.jar"
kotlinc app/src/main/java/br/com/psicoagenda/backup/BoundedGzip.kt \
  scripts/ValidarGzipSeguro.kt -include-runtime -d "$out/gzip.jar"
java -jar "$out/gzip.jar"
python3 scripts/testar-permissoes-apk.py
