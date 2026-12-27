"""Import a complete signed game set without modifying the source folder."""
import hashlib
import json
from pathlib import Path
import shutil
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parents[1]
LOCK = json.loads((ROOT / 'tools/windows-player/runtime-lock.json').read_text(encoding='utf-8'))
PROFILE = LOCK['profile']
PAYLOAD = ROOT / 'original' / PROFILE / 'payload'
PACKAGES = {p['name']: p['sha256'] for p in LOCK['packages']}
APK, = (name for name in PACKAGES if name.endswith('.apk'))
LIBRARY = 'analysis/libMonsterLife.installed-original.so'


def digest(path):
    with path.open('rb') as stream:
        return hashlib.file_digest(stream, 'sha256').hexdigest()


def import_game(folder, root):
    sources = {}
    for path in folder.iterdir():
        if not path.is_file() or path.suffix.lower() not in ('.apk', '.obb'):
            continue
        candidates = [p for p in LOCK['packages'] if p['size'] == path.stat().st_size]
        sha = digest(path) if candidates else None
        pin = next((p for p in candidates if p['sha256'] == sha), None)
        if not pin or pin['name'] in sources:
            raise ValueError(f'Unexpected or duplicate game file: {path.name}')
        sources[pin['name']] = path
    missing = PACKAGES.keys() - sources.keys()
    if missing:
        raise ValueError('Missing signed game files: ' + ', '.join(sorted(missing)))

    target = root / 'original' / PROFILE
    if target.exists():
        for name, sha in PACKAGES.items():
            if digest(target / 'payload' / name) != sha:
                raise ValueError(f'Existing game file differs: {name}')
        if digest(target / LIBRARY) != LOCK['armSha256']:
            raise ValueError('Existing library differs')
        print('Verified existing signed game files:', target)
        return

    target.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=target.parent) as temp:
        stage = Path(temp) / PROFILE
        payload = stage / 'payload'
        payload.mkdir(parents=True)
        for name, source in sources.items():
            shutil.copyfile(source, payload / name)
            if digest(payload / name) != PACKAGES[name]:
                raise ValueError(f'Game file changed during import: {name}')
        with zipfile.ZipFile(payload / APK) as archive:
            library = stage / LIBRARY
            library.parent.mkdir()
            library.write_bytes(archive.read('lib/armeabi-v7a/libMonsterLife.so'))
        if digest(library) != LOCK['armSha256']:
            raise ValueError('Unexpected ARM library')
        stage.rename(target)
    print('Imported signed game files:', target)
