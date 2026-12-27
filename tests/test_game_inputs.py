"""Exercise the source importer with synthetic archives only."""
from pathlib import Path
import hashlib
import sys
import tempfile
import unittest
from unittest.mock import patch
import zipfile

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / 'tools'))
import game_inputs as game


class GameInputsTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.folder = self.root / 'files with spaces'
        self.folder.mkdir()
        self.target = self.root / 'original' / game.PROFILE
        self.apk = self.folder / 'renamed.APK'
        with zipfile.ZipFile(self.apk, 'w') as archive:
            archive.writestr('lib/armeabi-v7a/libMonsterLife.so', b'fixture')
        (self.folder / 'one.obb').write_bytes(b'main')
        (self.folder / 'two.obb').write_bytes(b'ptch')
        (self.folder / 'notes.txt').write_text('ignored', encoding='utf-8')
        lock = {'armSha256': hashlib.sha256(b'fixture').hexdigest(), 'packages': []}
        for name, file in zip(game.PACKAGES, [self.apk, self.folder / 'one.obb', self.folder / 'two.obb']):
            lock['packages'].append(dict(name=name, size=file.stat().st_size, sha256=game.digest(file)))
        pins = {p['name']: p['sha256'] for p in lock['packages']}
        mocked = patch.multiple(game, LOCK=lock, PACKAGES=pins)
        mocked.start()
        self.addCleanup(mocked.stop)

    def test_renamed_set_repeat_and_cache_protection(self):
        before = game.digest(self.apk)
        game.import_game(self.folder, self.root)
        game.import_game(self.folder, self.root)
        self.assertEqual(game.digest(self.apk), before)
        self.assertEqual(game.digest(self.target / 'payload' / game.APK), before)
        library = self.target / game.LIBRARY
        self.assertEqual(library.read_bytes(), b'fixture')
        library.write_bytes(b'changed')
        with self.assertRaises(ValueError):
            game.import_game(self.folder, self.root)
        self.assertEqual(library.read_bytes(), b'changed')

    def test_invalid_sets_never_install(self):
        extra = self.folder / 'other.apk'
        extra.write_bytes(b'unknown')
        with self.assertRaises(ValueError):
            game.import_game(self.folder, self.root)
        extra.unlink()
        (self.folder / 'two.obb').write_bytes(b'bad!')
        with self.assertRaises(ValueError):
            game.import_game(self.folder, self.root)
        (self.folder / 'two.obb').unlink()
        with self.assertRaises(ValueError):
            game.import_game(self.folder, self.root)
        self.assertFalse(self.target.exists())

    def test_invalid_member_discards_staging_directory(self):
        game.LOCK['armSha256'] = '0' * 64
        with self.assertRaises(ValueError):
            game.import_game(self.folder, self.root)
        self.assertEqual(list(self.target.parent.iterdir()), [])


if __name__ == '__main__':
    unittest.main()
