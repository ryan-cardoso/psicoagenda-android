#!/usr/bin/env python3
"""Extrai a FUNÇÃO REAL de validação do aplicativo para um harness JVM sem Android.
Não muda a fonte principal. Os testes verificam regras, não banco físico/Android.
"""
from pathlib import Path
import sys
src=Path(sys.argv[1]).read_text()
start=src.index('    fun validate(s: Snapshot) {')
end=src.rfind('\n}')  # validação é o último membro do objeto de backup
assert end > start
func=src[start:end]
output='''package br.com.psicoagenda.tests
import br.com.psicoagenda.backup.Snapshot
import br.com.psicoagenda.data.*
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
object ProductionBackupValidator {
'''+func+'''\n}
'''
Path(sys.argv[2]).write_text(output)
