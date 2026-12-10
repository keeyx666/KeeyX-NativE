#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

bash tools/verify-core.sh
python3 - <<'PY'
from pathlib import Path
import re
import xml.etree.ElementTree as ET

root = Path('.')
manifest = ET.parse(root / 'app/src/main/AndroidManifest.xml').getroot()
ns = {'a': 'http://schemas.android.com/apk/res/android'}
app = manifest.find('application')
assert app is not None, 'application manifest tidak ditemukan'
assert app.get('{http://schemas.android.com/apk/res/android}label') == 'KeeyX', 'label aplikasi bukan KeeyX'
activities = app.findall('activity')
assert any(a.get('{http://schemas.android.com/apk/res/android}name') == '.MainActivity' for a in activities), 'MainActivity tidak terdaftar'
services = {s.get('{http://schemas.android.com/apk/res/android}name'): s for s in app.findall('service')}
assert '.MusicPlaybackService' in services, 'MusicPlaybackService tidak terdaftar'
assert '.VolumeService' in services, 'VolumeService tidak terdaftar'

build = (root / 'app/build.gradle').read_text()
assert re.search(r'applicationId\s+[\'\"]com\.x\.keeyx[\'\"]', build), 'applicationId tidak sesuai'
assert re.search(r'minSdk\s+24', build), 'minSdk berubah dari baseline 24'
assert re.search(r'targetSdk\s+35', build), 'targetSdk tidak 35'

# Cegah implementasi WebView/Capacitor masuk ke kode runtime (komentar tidak dihitung).
for p in (root / 'app/src/main/java').rglob('*.java'):
    src = p.read_text(errors='replace')
    src = re.sub(r'/\*.*?\*/|//[^\n]*', '', src, flags=re.S)
    forbidden = [r'\bextends\s+BridgeActivity\b', r'\bnew\s+WebView\b',
                 r'\bWebViewClient\b', r'\bWebChromeClient\b',
                 r'\baddJavascriptInterface\s*\(', r'\bandroid\.webkit\.WebView\b']
    for pattern in forbidden:
        assert not re.search(pattern, src), f'Runtime hybrid/WebView terdeteksi: {p} ({pattern})'

# Nama class publik harus sama dengan nama file (penyebab umum gagal compile di Gradle).
for p in (root / 'app/src/main/java').rglob('*.java'):
    src = re.sub(r'/\*.*?\*/|//[^\n]*', '', p.read_text(errors='replace'), flags=re.S)
    for m in re.finditer(r'^public\s+(?:final\s+|abstract\s+)*(?:class|interface|enum)\s+(\w+)', src, flags=re.M):
        assert m.group(1) == p.stem, f'Class publik {m.group(1)} berada di file {p.name}'

workflow = (root / '.github/workflows/android-native.yml').read_text()
for required in ('java-version:', 'gradle-version:', 'assembleDebug', 'KeeyX.apk', 'upload-artifact@v4'):
    assert required in workflow, f'Workflow build kehilangan konfigurasi: {required}'

print('Project configuration audit: PASS (manifest, package, services, native runtime, CI artifact)')
PY
