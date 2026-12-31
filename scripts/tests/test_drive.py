import io
import os
import sys
import unittest
from contextlib import redirect_stderr, redirect_stdout
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest.mock import call, patch

from scripts.drive import check_drive, check_layers


class DriveChecks(unittest.TestCase):
    def setUp(self):
        self.enterContext(redirect_stdout(io.StringIO()))

    def test_layer_probes_use_distinct_fixtures_and_capture_stages(self):
        for version, fixture, stages, verifier in (
            ("1.21.1", "gameplay", ["world", "ui", "final", "all"], "check_opengl"),
            ("26.4.1", "new-normal", ["all", "world", "ui"], "check_vulkan"),
        ):
            with (
                self.subTest(version=version),
                patch.object(check_layers, "Drive", autospec=True) as session,
                patch.object(check_layers, verifier, side_effect=RuntimeError("bad pixels")),
                patch.dict(os.environ, MCE2E_MODS_DIR="unrelated"),
                patch.object(sys, "argv", ["layers", "--minecraft", version, "--loader", "fabric",
                                           "--jar", "runner.jar"]),
            ):
                with self.assertRaisesRegex(RuntimeError, "bad pixels"):
                    check_layers.main()
                drive = session.return_value
                env = session.call_args.kwargs["env"]
                self.assertEqual(env["MCE2E_MINECRAFT"], version)
                self.assertNotIn("MCE2E_MODS_DIR", env)
                commands = [c.args for c in drive.call_args_list]
                self.assertIn(f"packages/scenario/worlds/definitions/{fixture}.json", commands[0])
                self.assertEqual([c[c.index("--stage") + 1] for c in commands if c[0] == "shot"], stages)
                self.assertEqual(commands[-1], ("stop",))

    def test_version_option_overrides_environment_and_launches_each_mode_once(self):
        with (
            TemporaryDirectory() as tmp,
            patch.object(check_drive, "ROOT", Path(tmp)),
            patch.object(check_drive, "check") as check,
            patch.dict(os.environ, MCE2E_MINECRAFT="1.20.1"),
            patch.object(sys, "argv", ["drive", "--minecraft", "1.18.2", "--loader", "forge"]),
        ):
            jar = Path(tmp, "build/packages/runner-cli/libs/runner-cli-1-all.jar")
            jar.parent.mkdir(parents=True)
            jar.touch()
            check_drive.main()
            self.assertEqual(check.call_args_list, [
                call("1.18.2", "forge", mode, jar, None) for mode in ("title", "integrated", "dedicated")
            ])

    def test_invalid_loader_or_saved_mode_never_launches(self):
        for args in (
            ("--loader", "neoforge"),
            ("--loader", "fabric", "--mode", "dedicated", "--saved-fixture", "saved"),
        ):
            with (
                self.subTest(args=args),
                patch.object(sys, "argv", ["drive", "--minecraft", "1.19.2", *args]),
                redirect_stderr(io.StringIO()),
                self.assertRaises(SystemExit) as error,
            ):
                check_drive.main()
            self.assertEqual(error.exception.code, 2)

    def test_reopened_world_must_already_contain_the_gold_block(self):
        with patch.dict(os.environ, JAVA_HOME="jdk"), patch.object(check_drive, "Drive", autospec=True) as session:
            drive = session.return_value
            drive.side_effect = [
                {"headless": True, "loader": "forge", "serverMode": "integrated"},
                {"inWorld": True, "integratedServer": True},
                {"players": [{}], "seed": 1234567890},
                {"state": {"recipes": [{"result": {"item": "minecraft:stick", "count": 4}}]}},
                {"block": "minecraft:air"},
                {"clientQuitRequested": True, "serverStopRequested": False},
            ]
            with self.assertRaisesRegex(RuntimeError, "Unexpected block"):
                check_drive.check("1.19.2", "forge", "integrated", "runner.jar", "saved.json")
            self.assertIn("saved.json", drive.call_args_list[0].args)
            self.assertNotIn("command", [c.args[0] for c in drive.call_args_list])
            drive.assert_called_with("stop")
