#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
kotlinc app/src/main/java/br/com/psicoagenda/domain/Rules.kt scripts/ValidarRegras.kt -include-runtime -d "$out/regras.jar"
java -jar "$out/regras.jar"
kotlinc scripts/teste-local/StubData.kt scripts/teste-local/StubSnapshot.kt scripts/teste-local/StubGson.kt \
  app/src/main/java/br/com/psicoagenda/sync/SyncMergeEngine.kt scripts/teste-local/TestarSincronizacao.kt \
  -include-runtime -d "$out/sync.jar"
java -jar "$out/sync.jar"
python3 scripts/teste-local/ExtrairValidacao.py \
  app/src/main/java/br/com/psicoagenda/backup/BackupManager.kt "$out/ValidadorExtraido.kt"
kotlinc scripts/teste-local/StubData.kt scripts/teste-local/StubSnapshot.kt \
  "$out/ValidadorExtraido.kt" scripts/teste-local/TestarValidacao.kt -include-runtime -d "$out/backup.jar"
java -jar "$out/backup.jar"
