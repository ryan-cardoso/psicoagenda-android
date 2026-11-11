#!/usr/bin/env python3
"""Verificacoes estaticas da v0.11. NAO equivalem a compilacao Android."""
from pathlib import Path
import re
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parents[1]
main = root / 'app/src/main/java/br/com/psicoagenda'
auto = (main / 'backup/AutoBackupManager.kt').read_text()
selector = (main / 'backup/LocalBackupSelector.kt').read_text()
settings = (main / 'ui/ExtendedScreens.kt').read_text()
release = (root / '.github/workflows/compilar-apk-final.yml').read_text()
manifest = ET.parse(root / 'app/src/main/AndroidManifest.xml').getroot()
namespace = '{http://schemas.android.com/apk/res/android}'
checks = {
    'Seletor puro inclui teste real Kotlin sem Android':
        (root / 'scripts/ValidarRecuperacaoLocal.kt').is_file() and
        (root / 'scripts/testar-recuperacao-local.sh').is_file(),
    'Testes unitarios JUnit adicionados ao Android':
        (root / 'app/src/test/java/br/com/psicoagenda/backup/LocalBackupSelectorTest.kt').is_file(),
    'Busca valida antes da substituicao atomica':
        auto.index('LocalBackupSelector.latestValid') < auto.index('BackupManager.replaceAll(db, snapshot)'),
    'Falha no banco nao e confundida com copia invalida':
        'BackupManager.replaceAll(db, snapshot)' in auto.split('LocalBackupSelector.latestValid(candidates)', 1)[1],
    'Seletor nao modifica banco nem remove arquivos':
        'AppDatabase' not in selector and '.delete(' not in selector and '.write' not in selector,
    'Dialogo explica risco de copia antiga':
        'cópia válida anterior' in settings,
    'Resultado informa copias mais recentes rejeitadas':
        'result.skippedNewerCopies' in settings,
    'Validacao no emulador precede assinatura':
        'needs: validacao' in release and 'connectedDebugAndroidTest' in release,
    'Credenciais de assinatura nao expostas em nivel de job':
        '    env:\n      SIGNING_KEYSTORE_BASE64' not in release and
        'PSICOAGENDA_KEY_PASSWORD: ${{ secrets.PSICOAGENDA_KEY_PASSWORD }}' in release,
    'Permissao de Internet ausente no manifesto-fonte':
        not any(p.attrib.get(namespace+'name') == 'android.permission.INTERNET'
                for p in manifest.findall('uses-permission')),
    'Backup Android de sistema desligado':
        manifest.find('application').attrib.get(namespace+'allowBackup') == 'false',
    'Versao de desenvolvimento incrementada':
        'versionName = "0.11.0-validacao"' in (root / 'app/build.gradle.kts').read_text(),
}
for name, passed in checks.items():
    if not passed:
        raise AssertionError(name)
    print('OK:', name)
print(f'ESTATICO: {len(checks)} verificacoes aprovadas (nao prova compilacao).')
