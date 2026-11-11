#!/usr/bin/env python3
"""Verificacoes estaticas da v0.12. NAO equivalem a compilacao Android."""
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
    'Backup faz leitura integral do arquivo no disco antes de girar copias':
        'readVerifiedLocalSnapshot(temp, expectedHash)' in auto and
        auto.index('readVerifiedLocalSnapshot(temp, expectedHash)') < auto.index('root.listFiles { f -> f.isFile'),
    'A copia ausente e recriada mesmo com data de preferencia recente':
        'previousFiles.isNotEmpty() &&' in auto,
    'Hash SHA256 do arquivo integra copia de producao e teste':
        (root / 'app/src/main/java/br/com/psicoagenda/backup/BackupDigest.kt').is_file() and
        (root / 'scripts/ValidarIntegridadeCopia.kt').is_file(),
    'Falha no primeiro cofre atualiza o formulario de senha':
        'vaultConfigured = SecureVault.isConfigured(applicationContext)' in
        (root / 'app/src/main/java/br/com/psicoagenda/MainActivity.kt').read_text(),
    'Teste de backup portatil incluido no teste de emulador':
        'BackupManager.createPortable' in
        (root / 'app/src/androidTest/java/br/com/psicoagenda/EncryptedDatabaseSmokeTest.kt').read_text(),
    'Compilacao automatica na branch main':
        'branches: [main]' in (root / '.github/workflows/compilar-apk-teste.yml').read_text(),
    'Versao de desenvolvimento incrementada':
        'versionName = "0.12.0-validacao"' in (root / 'app/build.gradle.kts').read_text(),
}
for name, passed in checks.items():
    if not passed:
        raise AssertionError(name)
    print('OK:', name)
print(f'ESTATICO: {len(checks)} verificacoes aprovadas (nao prova compilacao).')
