#!/usr/bin/env python3
"""Exige evidência de execução, sem falhas/ignorados, nos dois layouts."""
from pathlib import Path
from xml.etree import ElementTree as ET
import sys

REQUIRED = {
    'userCanCreateVaultNavigateAndRecoverSession',
    'agendaRecurrenceRescheduleAndPaymentsPreserveHistory',
    'encryptedRoomDatabaseSurvivesLockAndReopen',
    'screenIsProtectedAgainstScreenshots',
    'portableBackupRestoresUnderDifferentSqlCipherKey',
    'conflictingRemoteAppointmentsNeverPartiallyModifyDatabase',
    'encryptedRemindersRearmWithVaultLocked',
    'notificationContainsNoPatientIdentifiersAndIsSecretOnLockscreen',
}

def check(directory, required):
    cases = []
    failures = skipped = 0
    for path in directory.rglob('*.xml'):
        root = ET.parse(path).getroot()
        for suite in root.iter('testsuite'):
            failures += int(suite.get('failures', '0')) + int(suite.get('errors', '0'))
            skipped += int(suite.get('skipped', '0'))
        for case in root.iter('testcase'):
            cases.append(case.get('name', ''))
            if any(child.tag in ('failure', 'error', 'skipped') for child in case):
                raise ValueError(f'Teste sem aprovação: {case.get("name")}')
    missing = required - set(cases)
    print(f'{directory.name}: {len(cases)} testes; falhas={failures}; ignorados={skipped}; casos={cases}')
    if missing or failures or skipped:
        raise ValueError(f'Evidência incompleta: ausentes={sorted(missing)}, falhas={failures}, ignorados={skipped}')
    return len(cases)

if __name__ == '__main__':
    root = Path(sys.argv[1])
    count = check(root / 'celular', REQUIRED)
    count += check(root / 'tablet', {'userCanCreateVaultNavigateAndRecoverSession'})
    print(f'VALIDAÇÃO CONCLUÍDA: {count} execuções aprovadas em dois layouts Android.')
