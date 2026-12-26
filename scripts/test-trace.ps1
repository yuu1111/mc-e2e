#requires -Version 7.4
$ErrorActionPreference = "Stop"
$outFile = "$PSScriptRoot/../artifacts/test-trace-$(New-Guid).json"
$state = @{ logs = 0; wait = 0 }
function MockJava {
    $global:LASTEXITCODE = 0
    $op = $args[3]
    switch ($op) {
        wait {
            $state.wait++
            $data = @{ frames = [int]$args[5] }
        }
        events {
            $side = $args[5]
            $after = [long]$args[7]
            $seq = switch ("$side/$after") {
                "client/0" { 1 }
                "client/1" { 2 }
                "server/0" { 9 }
            }
            $data = @{ next = $after; latest = $after; events = @(); dropped = 0 }
            if ($seq) {
                $data.next = $seq
                $data.latest = if ($side -eq "client") { 2 } else { 9 }
                $data.dropped = $seq - $after - 1
                $data.events = @(@{ type = "sample"; seq = $seq; timeMs = 1700000000000L; data = @{ x = 7 } })
            }
        }
        logs {
            if ($args -contains "--raw") { throw "Unexpected raw log" }
            $state.logs++
            $lines = switch ($state.logs) { 1 { "a", "b" } 2 { "b", "b" } 3 { "c", "d" } }
            $data = @{ entries = @($lines | ForEach-Object { @{ level = "INFO"; message = $_ } }) }
        }
        default { throw "Unexpected drive verb $op" }
    }
    ConvertTo-Json -InputObject @{ ok = $true; data = $data } -Compress -Depth 10
}

function Check($condition, $description) {
    if (!$condition) { throw $description }
}

try {
    $rows = @(& "$PSScriptRoot/trace.ps1" -RunId test -Out $outFile -Java MockJava -Frames 2 -Samples 3)
    $events = (ConvertFrom-Json -InputObject ([IO.File]::ReadAllText($outFile)) -AsHashtable).traceEvents
    Check ($rows.Count -eq $events.Count) "Trace and stdout differ"
    Check ($state.wait -eq 3 -and $state.logs -eq 3) "Sampling did not stop"
    $frames = @($events | Where-Object ph -eq X)
    Check ($frames.Count -eq 3 -and $frames[0].args.frames -eq 2 -and $frames[0].dur -ge 0) "Frame spans"
    $items = @($events | Where-Object name -eq sample)
    Check (($items.args.seq -join ",") -eq "1,2,9") "Independent cursors and pagination"
    Check ($items[0].ts -eq 1700000000000000L -and $items[0].args.data.x -eq 7) "Event time and payload"
    Check (($events | Where-Object name -eq dropped).args.count -eq 8) "Dropped events not reported"
    Check (($events | Where-Object name -eq "possible gap").cat -eq "logs") "Log window replaced"
    Check ((($events | Where-Object name -eq INFO).args.message -join "") -ceq "abbcd") "Repeated log lines"
    "PASS trace and stream: $($events.Count) records"
} finally {
    if (Test-Path -LiteralPath $outFile) {
        $file = (Resolve-Path -LiteralPath $outFile).Path
        if ($file -eq [IO.Path]::GetFullPath($outFile)) { [IO.File]::Delete($file) }
    }
}
