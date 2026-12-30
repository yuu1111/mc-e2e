import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

from scripts.ci import check_gametest


class GameTestResult(unittest.TestCase):
    def test_requires_both_successful_exit_and_pass_marker_in_current_log(self):
        with tempfile.TemporaryDirectory() as directory:
            log = Path(directory, "gametest.log")
            command = [sys.executable, "-c", "print('mce2e120:sand_falls passed')"]
            check_gametest(command, log)
            self.assertIn(b"mce2e120:sand_falls passed", log.read_bytes())
            with self.assertRaisesRegex(RuntimeError, "missing mce2e120:sand_falls passed"):
                check_gametest([sys.executable, "-c", "print('another test passed')"], log)
            with self.assertRaises(subprocess.CalledProcessError) as error:
                check_gametest([*command[:2], command[2] + "; raise SystemExit(7)"], log)
            self.assertEqual(error.exception.returncode, 7)


if __name__ == "__main__":
    unittest.main()
