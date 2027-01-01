from pathlib import Path
import hashlib
import sys
import zipfile

apk = Path(sys.argv[1])
pins = {
    'assets/ReAligned-Qwen3.5-0.8B-Q4_K.gguf': '06d1b6697ce4ed1a6441b085b766abc764c36aaacd71461a9c4faafa5545ffc6',
    'assets/vosk-model-small-cn-0.22.zip': '3af8b0e7e0f835ae9d414ce5df580237a3cfb08d586c9fbbb0f7ff29ad5b14ba',
}
with zipfile.ZipFile(apk) as source:
    assert 'lib/arm64-v8a/libenfold_ai.so' in source.namelist()
    for name, expected in pins.items():
        with source.open(name) as f:
            assert hashlib.file_digest(f, 'sha256').hexdigest() == expected, name
with apk.open('rb') as f:
    expected_apk = hashlib.file_digest(f, 'sha256').hexdigest()
name = 'Enfold-0.0.1-913dfef-ARM64'
with zipfile.ZipFile(name + '.zip', 'w', compression=zipfile.ZIP_DEFLATED, compresslevel=3) as output:
    output.write(apk, name + '.apk')
    output.writestr('README.txt', 'Enfold recovery preview, version 0.0.1 (1).\n'
        'Source: 913dfef43c06b8d7a962ddace76b50f15516c7eb\n'
        'This debug-signed package is not a production update. Do not uninstall your current app if the signatures differ.\n'
        'The build has not been tested on a phone.\nAPK SHA-256: ' + expected_apk + '\n')
with zipfile.ZipFile(name + '.zip') as packed:
    with packed.open(name + '.apk') as f:
        assert hashlib.file_digest(f, 'sha256').hexdigest() == expected_apk
print('Verified APK SHA-256:', expected_apk)
