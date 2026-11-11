#!/usr/bin/env python3
"""Testes sem Android SDK do validador que rodará depois da compilação real."""
import importlib.util
from pathlib import Path
p = Path(__file__).parent / 'verificar-permissoes-apk.py'
spec = importlib.util.spec_from_file_location('validator',p)
validator = importlib.util.module_from_spec(spec)
spec.loader.exec_module(validator)
normal = "uses-permission: name='android.permission.CAMERA'\n"
assert 'android.permission.CAMERA' in validator.validate(normal)
assert validator.validate('package: name=\'br.com.psicoagenda\'') == set()
try:
    validator.validate("uses-permission: name='android.permission.INTERNET'")
except ValueError:
    pass
else:
    raise AssertionError('INTERNET deveria falhar')
assert 'android.permission.POST_NOTIFICATIONS' in validator.validate("uses-permission: name='android.permission.POST_NOTIFICATIONS'")
print('OK: 4 verificações do validador de permissões do APK')
