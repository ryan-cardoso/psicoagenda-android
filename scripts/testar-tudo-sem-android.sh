#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
bash scripts/testar-nucleo-local.sh
bash scripts/testar-backup-criptografia.sh
python3 scripts/verificar-estrutura-v07.py
