#!/usr/bin/env bash
# Uso interno: chave/senha nunca entram no GitHub nem nos argumentos em texto claro.
set -euo pipefail
if [ "$#" -ne 5 ]; then
  echo 'Uso: assinar-apk-local.sh PASTA_ARTEFATO KEYSTORE ARQUIVO_SENHA APK_SAIDA SHA_CODIGO' >&2
  exit 2
fi
artifact_directory="$1"
keystore_path="$2"
password_path="$3"
output_apk="$4"
expected_source_sha="$5"
python3 - "$artifact_directory" "$expected_source_sha" <<'PY'
import hashlib,sys
from pathlib import Path
root=Path(sys.argv[1])
if (root/'CODIGO_VALIDADO.txt').read_text().strip()!=sys.argv[2]:
 raise SystemExit('Artefato não corresponde ao código validado.')
for line in (root/'SHA256SUMS.txt').read_text().splitlines():
 expected,name=line.split(maxsplit=1)
 relative=Path(name.lstrip('*'))
 if relative.is_absolute() or '..' in relative.parts: raise SystemExit('Caminho inválido no manifesto de integridade.')
 path=root/relative
 if hashlib.sha256(path.read_bytes()).hexdigest()!=expected:
  raise SystemExit('Integridade recusada: '+path.name)
print('Artefato íntegro e revisão de código conferida.')
PY
export LD_LIBRARY_PATH="$artifact_directory/lib64${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"
chmod u+x "$artifact_directory/zipalign" "$artifact_directory/aapt"
"$artifact_directory/zipalign" -c -P 16 -v 4 "$artifact_directory/app-release-unsigned.apk"
java -jar "$artifact_directory/apksigner.jar" sign \
  --ks "$keystore_path" --ks-key-alias psicoagenda-release \
  --ks-pass "file:$password_path" --key-pass "file:$password_path" \
  --v4-signing-enabled false --out "$output_apk" "$artifact_directory/app-release-unsigned.apk"
java -jar "$artifact_directory/apksigner.jar" verify --verbose --print-certs "$output_apk"
"$artifact_directory/zipalign" -c -P 16 -v 4 "$output_apk"
sha256sum "$output_apk"
