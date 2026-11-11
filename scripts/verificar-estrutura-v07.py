#!/usr/bin/env python3
"""Checagem ESTATICA, nao compila Android e nao prova execucao em aparelhos."""
from pathlib import Path
import xml.etree.ElementTree as ET
import yaml

root=Path(__file__).resolve().parents[1]
android=root/'app/src/main/java/br/com/psicoagenda'
kt=list(android.rglob('*.kt'))
assert len(kt)>=20
for path in kt:
    text=path.read_text(encoding='utf-8')
    assert text.startswith('package '),path
    assert '\x00' not in text,path

manifest=(root/'app/src/main/AndroidManifest.xml').read_text()
ET.fromstring(manifest)
for file in (root/'app/src/main/res').rglob('*.xml'):
    ET.parse(file)
assert 'android.permission.INTERNET' not in manifest
assert 'android:allowBackup="false"' in manifest
assert 'android.permission.USE_BIOMETRIC' in manifest
assert 'FLAG_SECURE' in (android/'MainActivity.kt').read_text()

vault=(android/'security/BiometricVault.kt').read_text()
assert 'AUTH_BIOMETRIC_STRONG' in vault
assert 'setUserAuthenticationRequired(true)' in vault
assert 'setUserAuthenticationParameters(0,' in vault
assert 'finishUnlock' in vault and 'finishEnrollment' in vault
assert 'openFromAuthenticatedBiometric' in (android/'security/SecureVault.kt').read_text()

backup=(android/'backup/BackupManager.kt').read_text()
assert 'PortableBackupCipher.encrypt(' in backup and 'PortableBackupCipher.decrypt(' in backup
assert 'Conflito de agenda em' in backup and 'Conflito entre bloqueios' in backup
assert 'withTransaction' in backup
assert 'backup portátil' in backup.lower()

settings=(android/'ui/ExtendedScreens.kt').read_text()
assert 'onToggleBiometrics' in settings and 'Desativar desbloqueio biométrico' in settings
assert 'ReminderScheduler.schedule(context, scheduledAppointments)' in settings

assert 'AutoBackupManager.maybeBackup' in (android/'MainActivity.kt').read_text()
assert 'androidx.biometric:biometric:1.1.0' in (root/'app/build.gradle.kts').read_text()
for file in (root/'.github/workflows').glob('*.yml'):
    data=yaml.safe_load(file.read_text())
    assert 'jobs' in data and 'permissions' in data
    assert 'assembleDebug' in str(data) or 'assembleRelease' in str(data)

print(f'PASSOU: estrutura XML/YAML, {len(kt)} fontes Kotlin, permissões e ligações de biometria/backup/lembretes.')
print('IMPORTANTE: isto NÃO prova compilação Gradle nem funcionamento no Android.')
