# /// script
# requires-python = ">=3.11"
# dependencies = ["perfetto==0.60.0"]
# ///

import argparse
import json
from collections import Counter
from pathlib import Path

from perfetto.trace_processor import TraceProcessor


def main():
    parser = argparse.ArgumentParser(
        description="Verify imported Perfetto slice counts."
    )
    parser.add_argument("--path", type=Path, required=True)
    path = parser.parse_args().path.resolve(strict=True)
    with path.open(encoding="utf-8-sig") as source:
        expected = Counter(e["cat"] for e in json.load(source)["traceEvents"])
    if not expected:
        raise SystemExit("No trace events to verify")
    with TraceProcessor(trace=str(path)) as processor:
        rows = processor.query(
            "SELECT category, count(*) AS n FROM slice GROUP BY category"
        )
        actual = {row.category: row.n for row in rows}
        if actual != expected:
            raise SystemExit(
                f"Trace counts differ: expected {dict(expected)}, imported {actual}"
            )
        print(json.dumps(actual, sort_keys=True))


if __name__ == "__main__":
    main()
