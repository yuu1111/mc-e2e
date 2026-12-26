#requires -Version 7.4
param(
    [Parameter(Mandatory)][ValidatePattern('^[A-Za-z0-9_-][A-Za-z0-9._-]*$')][string]$RunId,
    [ValidateRange(1, 10000)][int]$Samples = 3,
    [ValidateRange(1, 10000)][int]$Frames = 1,
    [ValidateSet("client", "server")][string[]]$Sides = @("client", "server"),
    [ValidateRange(1, 4096)][int]$LogLimit = 100,
    [ValidateSet("TRACE", "DEBUG", "INFO", "WARN", "ERROR", "FATAL")][string]$Level = "INFO",
    [string]$Out = "artifacts/trace-$RunId.json",
    [string]$Java = "java"
)

$ErrorActionPreference = "Stop"
$root = Split-Path $PSScriptRoot
$jar = (Get-Item "$root/packages/runner-cli/build/libs/runner-cli-*-all.jar").FullName
if (@($jar).Count -ne 1) { throw "Build a single runner jar first" }

function Drive {
    $reply = & $Java -jar $jar drive @args --repo-root $root --run-id $RunId --json | ConvertFrom-Json -AsHashtable -Depth 280
    if ($LASTEXITCODE -or !$reply.ok) { throw "$($args[0]): $($reply.error.message)" }
    return $reply.data
}

function Micros {
    return [datetimeoffset]::UtcNow.ToUnixTimeMilliseconds() * 1000L
}

function Emit($name, $category, $track, $stamp, $details, $duration = $null) {
    $event = [ordered]@{ name = $name; cat = $category; pid = 1; tid = $track; ts = $stamp; args = $details }
    if ($null -eq $duration) {
        $event.ph = "i"
        $event.s = "t"
    } else {
        $event.ph = "X"
        $event.dur = $duration
    }
    $line = ConvertTo-Json -InputObject $event -Compress -Depth 100
    if ($stream.started) { $writer.WriteLine(",") }
    $stream.started = $true
    $writer.Write($line)
    $writer.Flush()
    $line
}

function Read-Events($side) {
    $track = if ($side -eq "client") { 2 } else { 3 }
    $until = $null
    do {
        $page = Drive events --side $side --after $cursor[$side] --limit 512
        # 発生が止まらないと終了できないため、最新の連番を毎回追い直さない。
        $until ??= $page.latest
        if ($page.dropped) {
            Emit "dropped" $side $track (Micros) @{ count = $page.dropped; after = $cursor[$side] }
        }
        foreach ($entry in $page.events) {
            Emit $entry.type $side $track ($entry.timeMs * 1000L) @{ seq = $entry.seq; data = $entry.data }
        }
        $cursor[$side] = $page.next
    } while ($cursor[$side] -lt $until)
}

function Get-Overlap([string[]]$before, [string[]]$now) {
    # 行を集合にすると同じミリ秒内に繰り返したログも消えてしまう。
    for ($size = [Math]::Min($before.Length, $now.Length); $size -gt 0; $size--) {
        $i = 0
        while ($i -lt $size -and $before[$before.Length - $size + $i] -ceq $now[$i]) { $i++ }
        if ($i -eq $size) { return $size }
    }
    return 0
}

$stream = @{ started = $false }
$cursor = @{ client = 0L; server = 0L }
$before = @()
$path = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Out)
$null = [IO.Directory]::CreateDirectory([IO.Path]::GetDirectoryName($path))
$writer = [IO.StreamWriter]::new([IO.File]::Open($path, [IO.FileMode]::CreateNew, [IO.FileAccess]::Write, [IO.FileShare]::Read))
try {
    $writer.Write('{"traceEvents":[')
    for ($sample = 1; $sample -le $Samples; $sample++) {
        $start = Micros
        $wait = Drive wait --frames $Frames --timeout-ms 120000
        if ($wait.frames -ne $Frames) { throw "Incomplete frame wait" }
        Emit "waitFrames" "drive" 1 $start @{ sample = $sample; frames = $Frames } ((Micros) - $start)
        foreach ($side in $Sides) { Read-Events $side.ToLowerInvariant() }
        $logs = Drive logs --level $Level --limit $LogLimit
        $stamp = Micros
        $now = @(foreach ($entry in $logs.entries) { ConvertTo-Json -InputObject $entry -Compress })
        $overlap = Get-Overlap $before $now
        if ($before.Length -and !$overlap) { Emit "possible gap" "logs" 4 $stamp @{ sample = $sample } }
        for ($i = $overlap; $i -lt $now.Length; $i++) {
            $entry = $logs.entries[$i]
            Emit $entry.level "logs" 4 $stamp $entry
        }
        $before = $now
    }
} finally {
    $writer.WriteLine(']}')
    $writer.Dispose()
}
