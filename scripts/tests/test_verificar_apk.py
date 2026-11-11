"""Testes do verificador de manifesto, sem exigir Android SDK."""
import importlib.util
from pathlib import Path
import unittest

f = Path(__file__).resolve().parents[1] / 'verificar-permissoes-apk.py'
spec = importlib.util.spec_from_file_location('verificar_apk', f)
mod = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mod)

GOOD_XML = """E: manifest (line=2)
 A: android:allowBackup(0x01010280)=(type 0x12)0x0
 A: android:usesCleartextTraffic(0x010104ec)=(type 0x12)0x0
"""
BADGING = "package: name='br.com.psicoagenda.app'\nuses-permission: name='android.permission.POST_NOTIFICATIONS'\n"

class ApkManifestTests(unittest.TestCase):
    def test_no_internet(self):
        self.assertEqual(mod.check_badging(BADGING, release=True), {'android.permission.POST_NOTIFICATIONS'})
    def test_no_internet_reject(self):
        with self.assertRaisesRegex(ValueError, 'INTERNET'):
            mod.check_badging(BADGING + "uses-permission: name='android.permission.INTERNET'\n")
    def test_release_rejects_debug(self):
        with self.assertRaisesRegex(ValueError, 'depuravel'):
            mod.check_badging(BADGING + 'application-debuggable\n', release=True)
    def test_debug_not_release(self):
        self.assertIsNotNone(mod.check_badging(BADGING + 'application-debuggable\n', release=False))
    def test_allowed_flags(self):
        self.assertTrue(mod.check_xmltree(GOOD_XML, release=True))
    def test_missing_allowbackup_fails_closed(self):
        with self.assertRaisesRegex(ValueError, 'allowBackup'):
            mod.check_xmltree(GOOD_XML.replace('android:allowBackup', 'android:unknown'))
    def test_backup_enabled_fails(self):
        with self.assertRaisesRegex(ValueError, 'Backup automatico'):
            mod.check_xmltree(GOOD_XML.replace('allowBackup(0x01010280)=(type 0x12)0x0', 'allowBackup(0x01010280)=(type 0x12)0x1'))
    def test_cleartext_enabled_fails(self):
        with self.assertRaisesRegex(ValueError, 'HTTP'):
            mod.check_xmltree(GOOD_XML.replace('usesCleartextTraffic(0x010104ec)=(type 0x12)0x0', 'usesCleartextTraffic(0x010104ec)=(type 0x12)0x1'))
    def test_debug_xml_release_fails(self):
        with self.assertRaisesRegex(ValueError, 'depuravel'):
            mod.check_xmltree(GOOD_XML + ' A: android:debuggable(0x0101000f)=(type 0x12)0x1\n', release=True)

if __name__ == '__main__':
    unittest.main()
