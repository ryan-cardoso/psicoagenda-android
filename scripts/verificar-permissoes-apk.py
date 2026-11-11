#!/usr/bin/env python3
"""Conferir permissoes e flags no APK realmente compilado.

Sem APK/AAPT a verificacao falha; nao se presume compilacao ou seguranca.
"""
from pathlib import Path
import argparse
import os
import re
import shutil
import subprocess
import sys


def find_aapt():
    sdk = os.environ.get('ANDROID_HOME') or os.environ.get('ANDROID_SDK_ROOT', '')
    candidates = sorted(Path(sdk, 'build-tools').glob('*/aapt'), reverse=True) if sdk else []
    return next((str(p) for p in candidates if p.is_file()), None) or shutil.which('aapt')


def check_badging(badging: str, release: bool = False):
    permissions = set(re.findall(r"uses-permission(?:-sdk-\d+)?: name='([^']+)'", badging))
    if 'android.permission.INTERNET' in permissions:
        raise ValueError('Permissao INTERNET encontrada no APK final mesclado.')
    if release and 'application-debuggable' in badging:
        raise ValueError('APK de release nao pode ficar depuravel (debuggable=true).')
    return permissions


def check_xmltree(xmltree: str, release: bool = False):
    def read_bool(name):
        # aapt mostra A: android:allowBackup(0x...)= (type 0x12)0x0
        rows = [line for line in xmltree.splitlines() if 'android:' + name in line and 'A:' in line]
        if len(rows) != 1:
            raise ValueError(f'Atributo android:{name} ausente ou ambiguo no manifesto mesclado.')
        m = re.search(r'\(type 0x12\)0x([01])\b', rows[0])
        if not m:
            raise ValueError(f'Nao foi possivel ler android:{name}: {rows[0].strip()}')
        return m.group(1) == '1'
    if read_bool('allowBackup'):
        raise ValueError('Backup automatico do Android nao pode estar habilitado.')
    if read_bool('usesCleartextTraffic'):
        raise ValueError('Trafego HTTP nao criptografado nao pode estar habilitado.')
    if release:
        # A flag pode ser omitida; quando explicita, deve ser false.
        entries = [line for line in xmltree.splitlines() if 'android:debuggable' in line and 'A:' in line]
        if entries and any(re.search(r'\(type 0x12\)0x1\b', line) for line in entries):
            raise ValueError('Manifesto de release esta depuravel.')
    return True


def main(argv=None):
    parser = argparse.ArgumentParser(description='Inspeciona o manifesto do APK usando aapt.')
    parser.add_argument('apk', type=Path)
    parser.add_argument('--release', action='store_true', help='Proibir APK depuravel')
    args = parser.parse_args(argv)
    if not args.apk.is_file():
        parser.error(f'APK nao encontrado: {args.apk}')
    aapt = find_aapt()
    if not aapt:
        parser.error('aapt ausente no SDK Android.')
    def dump(*command):
        # aapt dump xmltree <APK> <caminho-no-APK>; badging usa apenas <APK>.
        if command[0] == 'xmltree':
            call_args = [aapt, 'dump', 'xmltree', str(args.apk), *command[1:]]
        else:
            call_args = [aapt, 'dump', *command, str(args.apk)]
        result = subprocess.run(call_args, text=True,
            stdout=subprocess.PIPE, stderr=subprocess.PIPE, check=True)
        return result.stdout
    badging = dump('badging')
    xmltree = dump('xmltree', 'AndroidManifest.xml')
    permissions = check_badging(badging, release=args.release)
    check_xmltree(xmltree, release=args.release)
    if not args.release and 'application-debuggable' in badging:
        print('APK de TESTES depuravel: NAO usar prontuarios reais.', file=sys.stderr)
    print(f'APK conferido: sem INTERNET, sem backup Android, HTTP claro desativado; '
          f'{len(permissions)} permissoes; release={args.release}.')

if __name__ == '__main__':
    main()
