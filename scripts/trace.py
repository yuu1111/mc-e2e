import argparse
import json
import re
import subprocess
import time
from pathlib import Path


def bounded(limit):
    def parse(text):
        value = int(text)
        if not 1 <= value <= limit:
            raise argparse.ArgumentTypeError(f"Expected 1..{limit}")
        return value

    return parse


def micros():
    return time.time_ns() // 1000


def event(name, category, track, stamp, details, duration=None):
    row = {
        "name": name,
        "cat": category,
        "pid": 1,
        "tid": track,
        "ts": stamp,
        "args": details,
    }
    if duration is None:
        row.update(ph="i", s="t")
    else:
        row.update(ph="X", dur=duration)
    return row


def read_events(drive, side, cursor):
    track = 2 if side == "client" else 3
    until = None
    while until is None or cursor[side] < until:
        after = cursor[side]
        page = drive("events", "--side", side, "--after", after, "--limit", 512)
        # 最新の連番を追い続けると、イベントが途切れない場合に終了できない。
        if until is None:
            until = page["latest"]
        if page["dropped"]:
            yield event(
                "dropped",
                side,
                track,
                micros(),
                {"count": page["dropped"], "after": after},
            )
        for entry in page["events"]:
            details = {"seq": entry["seq"], "data": entry["data"]}
            yield event(entry["type"], side, track, entry["timeMs"] * 1000, details)
        cursor[side] = page["next"]
        if cursor[side] <= after < until:
            raise SystemExit(f"{side} event cursor stalled at {after}")


def overlap(before, now):
    # 集合では同じミリ秒に繰り返したログまで消えてしまう。
    for size in range(min(len(before), len(now)), 0, -1):
        if before[-size:] == now[:size]:
            return size
    return 0


def sample_events(args, drive):
    cursor = {"client": 0, "server": 0}
    before = []
    for sample in range(1, args.samples + 1):
        start = micros()
        wait = drive("wait", "--frames", args.frames, "--timeout-ms", 120000)
        if wait["frames"] != args.frames:
            raise SystemExit("Incomplete frame wait")
        details = {"sample": sample, "frames": args.frames}
        yield event("waitFrames", "drive", 1, start, details, micros() - start)
        for side in args.sides:
            yield from read_events(drive, side, cursor)
        now = drive("logs", "--level", args.level, "--limit", args.log_limit)["entries"]
        stamp = micros()
        shared = overlap(before, now)
        if before and not shared:
            yield event("possible gap", "logs", 4, stamp, {"sample": sample})
        for entry in now[shared:]:
            yield event(entry["level"], "logs", 4, stamp, entry)
        before = now


def main():
    parser = argparse.ArgumentParser(
        description="Stream drive events and save a Chrome trace."
    )
    parser.add_argument("--run-id", required=True)
    parser.add_argument("--samples", type=bounded(10000), default=3)
    parser.add_argument("--frames", type=bounded(10000), default=1)
    sides = ("client", "server")
    parser.add_argument(
        "--sides", nargs="+", type=str.lower, choices=sides, default=sides
    )
    parser.add_argument("--log-limit", type=bounded(4096), default=100)
    levels = ("TRACE", "DEBUG", "INFO", "WARN", "ERROR", "FATAL")
    parser.add_argument("--level", type=str.upper, choices=levels, default="INFO")
    parser.add_argument("--out", type=Path)
    parser.add_argument("--java", default="java")
    args = parser.parse_args()
    if not re.fullmatch(r"[A-Za-z0-9_-][A-Za-z0-9._-]*", args.run_id):
        parser.error("Invalid --run-id")

    root = Path(__file__).resolve().parents[1]
    jars = list(root.glob("packages/runner-cli/build/libs/runner-cli-*-all.jar"))
    if len(jars) != 1:
        raise SystemExit("Build a single runner jar first")

    def drive(verb, *options):
        command = [
            args.java,
            "-jar",
            jars[0],
            "drive",
            verb,
            *map(str, options),
            "--repo-root",
            root,
            "--run-id",
            args.run_id,
            "--json",
        ]
        result = subprocess.run(command, check=False, stdout=subprocess.PIPE)
        reply = json.loads(result.stdout)
        if result.returncode or not reply.get("ok"):
            message = (reply.get("error") or {}).get(
                "message", f"exit {result.returncode}"
            )
            raise SystemExit(f"{verb}: {message}")
        return reply["data"]

    path = args.out or Path(f"artifacts/trace-{args.run_id}.json")
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("x", encoding="utf-8") as writer:
        writer.write('{"traceEvents":[')
        try:
            for index, row in enumerate(sample_events(args, drive)):
                line = json.dumps(row, separators=(",", ":"))
                if index:
                    writer.write(",\n")
                writer.write(line)
                writer.flush()
                print(line, flush=True)
        finally:
            writer.write("]}\n")


if __name__ == "__main__":
    main()
