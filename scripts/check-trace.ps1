#requires -Version 7.4
param([Parameter(Mandatory)][string]$Path)

$ErrorActionPreference = "Stop"
$file = (Resolve-Path -LiteralPath $Path).Path
$check = @'
import json, sys
from perfetto.trace_processor import TraceProcessor

path = sys.argv[1]
with open(path, encoding="utf-8-sig") as f:
    events = json.load(f)["traceEvents"]
expected = {}
for e in events:
    category = e["cat"]
    expected[category] = expected.get(category, 0) + 1
if not expected:
    raise SystemExit("No trace events to verify")
with TraceProcessor(trace=path) as processor:
    rows = processor.query("SELECT category, count(*) AS n FROM slice GROUP BY category")
    actual = {r.category: r.n for r in rows}
    if actual != expected:
        raise SystemExit(f"Trace counts differ: expected {expected}, imported {actual}")
    print(json.dumps(actual, sort_keys=True))
'@
uv run --no-project --with perfetto==0.60.0 python -c $check $file
if ($LASTEXITCODE) { throw "Perfetto trace verification failed ($LASTEXITCODE)" }
