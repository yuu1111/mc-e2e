import io
import json
import runpy
import shutil
import subprocess
import sys
from contextlib import redirect_stdout
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest import TestCase
from unittest.mock import patch


def main():
    check = TestCase()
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
            check.assertNotIn("--raw", command)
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
        jar = root / "packages/runner-cli/build/libs/runner-cli-test-all.jar"
        jar.parent.mkdir(parents=True)
        jar.touch()
        script = root / "scripts/trace.py"
        script.parent.mkdir()
        shutil.copyfile(Path(__file__).with_name("trace.py"), script)
        out = root / "artifacts/test-trace.json"
        argv = [
            str(script),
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
            patch.object(subprocess, "run", mock_java),
            redirect_stdout(stream),
        ):
            runpy.run_path(str(script), run_name="__main__")
        events = json.loads(out.read_text(encoding="utf-8"))["traceEvents"]

    check.assertEqual(
        events, [json.loads(line) for line in stream.getvalue().splitlines()]
    )
    frames = [e for e in events if e["ph"] == "X"]
    check.assertEqual([e["args"]["frames"] for e in frames], [2, 2, 2])
    for frame in frames:
        check.assertGreaterEqual(frame["dur"], 0)
    items = [e for e in events if e["name"] == "sample"]
    check.assertEqual([e["args"]["seq"] for e in items], [1, 2, 9])
    check.assertEqual(items[0]["ts"], 1700000000000000)
    check.assertEqual(items[0]["args"]["data"]["x"], 7)
    check.assertEqual(
        [e["args"]["count"] for e in events if e["name"] == "dropped"], [8]
    )
    check.assertEqual(
        [e["cat"] for e in events if e["name"] == "possible gap"], ["logs"]
    )
    messages = [e["args"]["message"] for e in events if e["name"] == "INFO"]
    check.assertEqual(messages, list("abbcd"))
    print(f"PASS trace and stream: {len(events)} records")


if __name__ == "__main__":
    main()
