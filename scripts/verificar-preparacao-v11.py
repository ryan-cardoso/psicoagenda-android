#!/usr/bin/env python3
"""Preflight estatico da entrega v0.11 (nao substitui compilacao Android)."""
from pathlib import Path
import xml.etree.ElementTree as ET
import re
import sys

root = Path(__file__).resolve().parents[1]
count = 0

def check(condition, description):
    global count
    assert condition, description
    count += 1
    print(f'OK {count:02}: {description}')

manifest = (root / 'app/src/main/AndroidManifest.xml').read_text()
xml = ET.fromstring(manifest)
ns = '{http://schemas.android.com/apk/res/android}'
app = xml.find('application')
check(app is not None and app.get(ns + 'allowBackup') == 'false', 'Backup automatico do Android desativado')
check(app.get(ns + 'usesCleartextTraffic') == 'false', 'Transporte HTTP em texto claro desativado')
check(not any(perm.get(ns + 'name') == 'android.permission.INTERNET'
              for perm in xml.findall('uses-permission')), 'Manifest fonte nao solicita INTERNET')
check((root / 'app/src/androidTest/java/br/com/psicoagenda/EncryptedDatabaseSmokeTest.kt').is_file(),
      'Teste instrumental de SQLCipher/Room incluido')

main = (root / 'app/src/main/java/br/com/psicoagenda/MainActivity.kt').read_text()
appearance = (root / 'app/src/main/java/br/com/psicoagenda/ui/Appearance.kt').read_text()
check('Appearance.unlockImages(applicationContext)' in main and 'Appearance.lockImages()' in main,
      'Fotos pessoais carregadas apos desbloqueio e limpas ao bloquear')
check('if (SecureVault.isOpen()) unlockImages(context)' in appearance,
      'Tema inicial nao abre fotos pessoais quando cofre bloqueado')

repo = (root / 'app/src/main/java/br/com/psicoagenda/data/AppRepository.kt').read_text()
vm = (root / 'app/src/main/java/br/com/psicoagenda/ui/MainViewModel.kt').read_text()
check('"A nova consulta está fora do expediente configurado."' in repo and
      'repository.reschedule(id, date, time, begin, finish)' in vm,
      'Remarcacoes verificam expediente configurado')

build = (root / 'app/build.gradle.kts').read_text()
check('versionName = "0.11.0-validacao"' in build and 'versionCode = 7' in build,
      'Versao de validacao (nao final) definida')
check('androidTestImplementation("androidx.test.ext:junit:1.2.1")' in build,
      'Dependencias de testes instrumentados configuradas')
ci = (root / '.github/workflows/validar-android-emulador.yml').read_text()
check('connectedDebugAndroidTest' in ci and 'android-emulator-runner@v2' in ci,
      'Workflow de emulador configurado para testar SQLCipher real')
check('on:' in ci and 'workflow_dispatch:' in ci,
      'Workflow exige inicio manual')
check((root / '.github/workflows/compilar-apk-final.yml').is_file(),
      'Workflow de APK assinado mantido')
check('AppDatabase.get(context).dao().allPatients()' in
      (root / 'app/src/androidTest/java/br/com/psicoagenda/EncryptedDatabaseSmokeTest.kt').read_text(),
      'Teste instrumentado exige releitura de banco apos bloqueio')
print(f'PREFLIGHT: {count} verificacoes estaticas passaram. NAO prova compilacao.')
