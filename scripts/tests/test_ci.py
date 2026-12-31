import subprocess
import sys
import tempfile
import unittest
from contextlib import redirect_stdout
from io import StringIO
from pathlib import Path
from threading import Event
from unittest.mock import patch

from scripts import ci
from scripts.ci import check_gametest


class Coverage(unittest.TestCase):
    def commands(self, track=None, execute=None):
        args = ["ci.py"] if track is None else ["ci.py", "--track", track]
        with redirect_stdout(StringIO()), patch.object(sys, "argv", args), \
                patch.object(ci, "run", side_effect=execute) as run, \
                patch.object(ci, "check_gametest") as server, \
                patch.object(ci, "check_saved_world") as saved, \
                patch.object(Path, "glob", side_effect=lambda pattern: [Path(__file__)]):
            ci.main()
        return [call.args for call in run.call_args_list], server.call_count, saved.call_count

    def test_push_builds_and_checks_renames_but_only_launches_two_titles(self):
        commands, servers, saves = self.commands()
        build, = [c for c in commands if "verifyAll" in c]
        self.assertTrue({"build", "test", "--max-workers=2"}.issubset(build))
        self.assertTrue(any("unittest" in c for c in commands))
        renames, = [c for c in commands if "--minecraft-jars" in c]
        games = renames[renames.index("--minecraft-jars") + 1:]
        self.assertEqual(len(games), len(ci.production.releases()))
        for i, version in enumerate(("1.10.2", "1.11.2", "1.12.2", "1.13.2", "1.14.4", "1.15.2", "1.16.5")):
            self.assertEqual(games[i], ci.production.REPO / f"build/packages/{version}/forge/forgegradle/minecraft.jar")
        launches = [c for c in commands if "-jar" in c]
        self.assertEqual([c[c.index("--loader") + 1] for c in launches], ["neoforge", "fabric"])
        for command in launches:
            self.assertIn("packages/scenario/cases/smoke/title-screen.json", command)
        self.assertEqual((servers, saves), (0, 0))
        self.assertFalse(any("scripts.production.check_production" in c or "scripts.drive.check_drive" in c for c in commands))

    def test_smoke_waits_for_rename_failure_even_when_titles_can_start(self):
        launched = Event()

        def execute(*cmd, **kwargs):
            if "--minecraft-jars" in cmd:
                self.assertTrue(launched.wait(timeout=2), "title launch blocked by rename check")
                raise subprocess.CalledProcessError(7, cmd)
            if "-jar" in cmd:
                launched.set()

        with self.assertRaises(subprocess.CalledProcessError) as error:
            self.commands(execute=execute)
        self.assertEqual(error.exception.returncode, 7)

    def test_manual_tracks_cover_every_release_once_and_supported_classic_loaders(self):
        versions = []
        for track in ("26.4.1+1.21.1", "1.20.1", "1.19.2", "1.18.2", "1.17.1", "1.16.5", "1.15.2", "1.14.4", "1.13.2", "1.12.2", "1.11.2", "1.10.2"):
            commands, servers, saves = self.commands(track)
            production, = [c for c in commands if "scripts.production.check_production" in c]
            versions.extend(production[production.index("--minecraft") + 1:])
            if track in ("1.10.2", "1.11.2", "1.12.2", "1.13.2", "1.14.4", "1.15.2", "1.16.5"):
                self.assertEqual((servers, saves), (0, 0))
                self.assertIn(f":{track}-forge:verifyArtifacts", sum(commands, ()))
                if track in ("1.10.2", "1.11.2", "1.12.2", "1.13.2"):
                    self.assertIn(f":packages:{track}:forge:assemble", sum(commands, ()))
                    self.assertFalse(any("fabric" in str(arg) for arg in sum(commands, ())))
                else:
                    self.assertIn(f":{track}-fabric:verifyArtifacts", sum(commands, ()))
            elif track in ci.production.CLASSIC_RELEASES:
                if track == "1.20.1":
                    self.assertIn(":packages:1.20.1:neoforge:assemble", sum(commands, ()))
                    self.assertIn(":1.20.1-neoforge:verifyArtifacts", sum(commands, ()))
                self.assertEqual(servers, 2)
                self.assertEqual(saves, 0 if track == "1.20.1" else 2)
                for action in ("run-suite", "scripts.drive.check_drive"):
                    self.assertCountEqual([c[c.index("--loader") + 1] for c in commands if action in c],
                                          ci.production.CLASSIC_RELEASES[track].loaders)
        self.assertCountEqual(versions, ci.production.releases().keys())


class GameTestResult(unittest.TestCase):
    def test_requires_both_successful_exit_and_pass_marker_in_current_log(self):
        with tempfile.TemporaryDirectory() as directory:
            log = Path(directory, "gametest.log")
            command = [sys.executable, "-c", "print('mce2e120:sand_falls passed')"]
            check_gametest(command, log)
            self.assertIn(b"mce2e120:sand_falls passed", log.read_bytes())
            with self.assertRaisesRegex(RuntimeError, "missing mce2e120:tracker passed"):
                check_gametest(command, log, vanilla=True)
            check_gametest([*command[:2], command[2] + "; print('mce2e120:tracker passed')"], log, vanilla=True)
            with self.assertRaisesRegex(RuntimeError, "missing mce2e120:sand_falls passed"):
                check_gametest([sys.executable, "-c", "print('another test passed')"], log)
            with self.assertRaises(subprocess.CalledProcessError) as error:
                check_gametest([*command[:2], command[2] + "; raise SystemExit(7)"], log)
            self.assertEqual(error.exception.returncode, 7)


if __name__ == "__main__":
    unittest.main()
