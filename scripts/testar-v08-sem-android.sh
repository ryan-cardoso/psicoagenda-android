#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
bash scripts/testar-tudo-sem-android.sh
python3 scripts/teste-local/testar_migracao_sync.py

out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
kotlinc app/src/main/java/br/com/psicoagenda/notify/ReminderTime.kt scripts/ValidarLembretes.kt -include-runtime -d "$out/lembretes.jar"
java -jar "$out/lembretes.jar"
