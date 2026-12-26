param([ValidateSet("integrated", "dedicated")] [string]$Server = "integrated")
$ErrorActionPreference = "Stop"
$dir = "artifacts/presets-$Server"
New-Item -ItemType Directory -Force $dir | Out-Null
foreach ($preset in "normal", "flat", "void", "large_biomes", "amplified") {
    $cases = foreach ($mode in "survival", "creative", "hardcore", "adventure", "spectator") {
        $id = "$preset-$mode"
        $hardcore = $mode -eq "hardcore"
        $difficulty = if ($hardcore) { "hard" } else { "normal" }
        $actualMode = if ($hardcore) { "survival" } else { $mode }
        $fixture = @{
            name = $id; source = "new"; worldName = $id
            generation = @{
                seed = 1234567890; worldType = $preset; structures = $false; bonusChest = $false
                gameMode = $mode; difficulty = $difficulty; allowCheats = $true
            }
            runtime = @{
                tickFreeze = $true
                commands = @("fill -3 249 -3 3 249 3 minecraft:stone")
                player = @{position = @{x = 0.5; y = 250; z = 0.5}}
            }
        }
        $fixture | ConvertTo-Json -Depth 10 | Set-Content -Encoding utf8NoBOM "$dir/$id-fixture.json"
        $scenario = @{
            name = $id; server = $Server; fixture = "$dir/$id-fixture.json"
            steps = @(@{
                action = "assertState"; client = @{inWorld = $true}
                server = @{
                    worldType = $preset; defaultGameMode = $actualMode; hardcore = $hardcore
                    difficulty = $difficulty; players = @(@{gameMode = $actualMode})
                }
            })
        }
        $scenario | ConvertTo-Json -Depth 10 | Set-Content -Encoding utf8NoBOM "$dir/$id.json"
        "$dir/$id.json"
    }
    $cases | ConvertTo-Json | Set-Content -Encoding utf8NoBOM "$dir/$preset-suite.json"
}
