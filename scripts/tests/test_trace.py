import io
import json
import subprocess
import sys
from contextlib import redirect_stdout
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest import TestCase
from unittest.mock import patch

from scripts.trace import __main__ as trace


class TraceTest(TestCase):
    def test_stream_matches_file_across_event_windows_and_log_gaps(self):
        windows = iter(["ab", "bb", "cd"])

        def mock_java(command, **kwargs):
            verb = command[4]
            if verb == "wait":
                data = {"frames": int(command[command.index("--frames") + 1])}
            elif verb == "events":
                side = command[command.index("--side") + 1]
                after = int(command[command.index("--after") + 1])
                seq = {("client", 0): 1, ("client", 1): 2, ("server", 0): 9}.get(
                    (side, after)
                )
                data = {"next": after, "latest": after, "events": [], "dropped": 0}
                if seq:
                    entry = {
                        "type": "sample",
                        "seq": seq,
                        "timeMs": 1700000000000,
                        "data": {"x": 7},
                    }
                    data.update(
                        next=seq,
                        latest=max(seq, 2),
                        dropped=seq - after - 1,
                        events=[entry],
                    )
            elif verb == "logs":
                self.assertNotIn("--raw", command)
                data = {
                    "entries": [
                        {"level": "INFO", "message": line} for line in next(windows)
                    ]
                }
            else:
                raise AssertionError(f"Unexpected drive verb {verb}")
            reply = json.dumps({"ok": True, "data": data}).encode()
            return subprocess.CompletedProcess(command, 0, stdout=reply)

        with TemporaryDirectory() as temp:
            root = Path(temp)
            jar = root / "build/packages/runner-cli/libs/runner-cli-test-all.jar"
            jar.parent.mkdir(parents=True)
            jar.touch()
            out = root / "artifacts/test-trace.json"
            argv = [
                "scripts.trace",
                "--run-id",
                "test",
                "--out",
                str(out),
                "--frames",
                "2",
                "--samples",
                "3",
            ]
            stream = io.StringIO()
            with (
                patch.object(sys, "argv", argv),
                patch.object(trace, "ROOT", root),
                patch.object(subprocess, "run", mock_java),
                redirect_stdout(stream),
            ):
                trace.main()
            events = json.loads(out.read_text(encoding="utf-8"))["traceEvents"]

        self.assertEqual(
            events, [json.loads(line) for line in stream.getvalue().splitlines()]
        )
        frames = [e for e in events if e["ph"] == "X"]
        self.assertEqual([e["args"]["frames"] for e in frames], [2, 2, 2])
        for frame in frames:
            self.assertGreaterEqual(frame["dur"], 0)
        items = [e for e in events if e["name"] == "sample"]
        self.assertEqual([e["args"]["seq"] for e in items], [1, 2, 9])
        self.assertEqual(items[0]["ts"], 1700000000000000)
        self.assertEqual(items[0]["args"]["data"]["x"], 7)
        self.assertEqual(
            [e["args"]["count"] for e in events if e["name"] == "dropped"], [8]
        )
        self.assertEqual(
            [e["cat"] for e in events if e["name"] == "possible gap"], ["logs"]
        )
        messages = [e["args"]["message"] for e in events if e["name"] == "INFO"]
        self.assertEqual(messages, list("abbcd"))
        print(f"PASS trace and stream: {len(events)} records")
