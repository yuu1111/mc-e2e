#requires -Version 7.4
param(
    [ValidateSet('integrated','dedicated')][string]$Server = 'integrated',
    [switch]$CheckPersistence,
    [string]$Java = 'java'
)

$ErrorActionPreference = "Stop"
$jar = (Get-Item "$PSScriptRoot/../packages/runner-cli/build/libs/runner-cli-*-all.jar").FullName
$id = "mods-$Server-$([guid]::NewGuid().ToString('N'))"

function Drive {
    $reply = & $Java -jar $jar drive @args --run-id $id --json | ConvertFrom-Json -AsHashtable
    if ($LASTEXITCODE -or !$reply.ok) { throw "$($args[0]): $($reply.error.message)" }
    $reply.data
}

function Check($condition, $label) {
    if (!$condition) { throw "Unexpected result: $label" }
    Write-Host "PASS $label"
}

function Click-Sprite($sprite) {
    $null = Drive infer --op click --kind sprite --sprite $sprite --center
}

function Search-Items($text, [switch]$Clear) {
    if ($Clear) {
        $null = Drive infer --op click --kind edit --center
        $null = Drive key --key a --modifiers '["ctrl"]'
        $null = Drive key --key backspace
        $null = Drive key --key escape
    }
    $null = Drive infer --op click --kind edit --center
    $null = Drive key --key type --text $text
    $null = Drive infer --kind text --text $text
    $null = Drive key --key escape
    Check (!(Drive infer --kind edit).element.focused) $text
}

function Check-Items($expected) {
    $result = Drive infer --kind item --all @args
    Check (!$result.drawTruncated -and $result.matches -eq $expected) "items $expected $args"
}

function Check-Page($number, $total) {
    $label = (Drive infer --kind text --page $number).element
    Check ($label.pages -eq $total) "page $number/$total"
}

function Move-Stack($item) {
    foreach ($owner in "player", "menu") {
        $selector = if ($owner -eq "player") { "--item" } else { "--accepts" }
        $null = Drive infer --op hover --kind slot --inventory $owner $selector $item
        $null = Drive wait --frames 3
        Check (Drive infer --kind slot --inventory $owner $selector $item).element.hovered "hover $owner $item"
        $null = Drive infer --op click --kind slot --inventory $owner $selector $item
    }
}

function Wait-Sync($expected) {
    $deadline = [datetime]::UtcNow.AddSeconds(15)
    do {
        if ($expected -eq "hand") {
            if ((Drive observe --target hand).item -eq "mekanism:enrichment_chamber") { return }
        } elseif ((Drive observe --target block --x 0 --y 100 --z 2).block -eq $expected) { return }
    } while ([datetime]::UtcNow -lt $deadline)
    throw "Client did not receive $expected"
}

function Machine {
    $nbt = Drive inspect --x 0 --y 100 --z 2
    if ($nbt.truncated -or $nbt.source -ne "nbt" -or $nbt.state.id -ne "mekanism:enrichment_chamber") { throw "Missing machine NBT" }
    $nbt.state
}

function Wait-Machine($condition) {
    $deadline = [datetime]::UtcNow.AddSeconds(30)
    do {
        $s = Machine
        if (& $condition $s) { return $s }
    } while ([datetime]::UtcNow -lt $deadline)
    throw "Machine timeout: progress=$($s.progress), control=$($s.control_type)"
}

function Open-Chest {
    $null = Drive command --command "setblock 0 100 2 minecraft:chest"
    Wait-Sync minecraft:chest
    $null = Drive interact --target block --x 0 --y 100 --z 2
    $null = Drive wait --frames 4
    $null = Drive infer --label-key container.chest
}

function Open-Config {
    Click-Sprite jei:icons/config_button
    $null = Drive wait --frames 3
    Click-Sprite jei:icons/config_button
    $null = Drive wait --frames 3
    $null = Drive infer --label-key $config
}

$config = "mezz_config_gui.config.screen.search"
$language = $env:MCE2E_LANGUAGE
Push-Location "$PSScriptRoot/.."
$previous = $env:MCE2E_MODS_DIR
try {
    & "$PSScriptRoot/fetch-mods.ps1"
    $env:MCE2E_MODS_DIR = "artifacts/mods20"
    if ($CheckPersistence) {
        $env:MCE2E_LANGUAGE = "en_us"
        $null = Drive start --headless --server $Server --fixture packages/scenario/fixtures/gameplay.json
        try {
            Open-Chest
            $null = Drive infer --kind item --item minecraft:oak_log
            Open-Config
            $null = Drive text --label-key $config --text "Hide Ingredients When Not Searching"
            $null = Drive wait --frames 3
            Click-Sprite mezz_config:checkbox
            $null = Drive key --key escape
            Check-Items 0
        } finally { $null = Drive stop }
        $from = $id
        $ini = "profile/drive/$from/client/config/jei/client/jei-client.ini"
        Check (Select-String -Quiet -LiteralPath $ini -Pattern "^\s*hideIngredientsWhenNotSearching\s*=\s*true\s*$") "saved JEI setting"
        $id = "$from-restart"
        $null = Drive start --headless --server $Server --fixture packages/scenario/fixtures/gameplay.json --config-from $from
        try {
            Open-Chest
            Check-Items 0
            Search-Items "diamond pickaxe"
            Check-Items 1 --item minecraft:diamond_pickaxe
        } finally { $null = Drive stop }
        return
    }
    $null = Drive start --headless --server $Server --fixture packages/scenario/fixtures/gameplay.json
    try {
        $sticks = Drive read --target recipe --recipe minecraft:stick
        $planks = $sticks.state.recipes[0].ingredients[0].alternatives
        Check (!$sticks.truncated -and $planks.Length -eq 13 -and $planks -contains "minecraft:oak_planks") "plank alternatives"
        Open-Chest
        $null = Drive infer --kind sprite --sprite jei:icons/arrow_next_v2
        $total = (Drive infer --kind text --page 1).element.pages
        $null = Drive infer --kind item --item minecraft:oak_log --count 1
        $scan = Drive pages --sprite jei:icons/arrow_next_v2 --timeout-ms 60000
        Check ($scan.pages -eq $total -and $scan.items -eq 2534) "all $total pages: $($scan.items) item draws"
        Check ($scan.materials.fluid -eq 21 -and $scan.materials.chemical -eq 64) "21 fluid and 64 chemical draws"
        $null = Drive resize --width 1600 --height 900 --gui-scale 3
        Search-Items "diamond pick|ダイヤ ツル"
        Check-Page 1 1
        Check-Items 1 --item minecraft:diamond_pickaxe
        $null = Drive infer --op hover --center --kind item --item minecraft:diamond_pickaxe
        $pick = Drive read --target recipe --item minecraft:diamond_pickaxe
        Check (!$pick.truncated -and $pick.state.recipes[0].id -eq "minecraft:diamond_pickaxe") "recipe id"
        Check ((Drive key --key r).screenAfter -eq "RecipesGui") "JEI RecipesGui"
        $recipe = Drive infer --kind item --background jei:slot --all
        $cells = $recipe.elements | ForEach-Object { "$($_.cell)=$($_.item)*$($_.count)" }
        Check (!$recipe.drawTruncated -and ($cells -join ",") -eq (
            "0=minecraft:diamond*1,1=minecraft:diamond*1,2=minecraft:diamond*1," +
            "4=minecraft:stick*1,7=minecraft:stick*1")) "pickaxe recipe"
        $null = Drive infer --kind item --background jei:output_slot --item minecraft:diamond_pickaxe --count 1
        $null = Drive key --key escape
        Search-Items "@mine stick|@mine 棒" -Clear
        Check-Items 1 --item minecraft:stick
        $null = Drive infer --op hover --center --kind item --item minecraft:stick
        Check ((Drive key --key u).screenAfter -eq "RecipesGui") "stick uses"
        $total = ((Drive infer --kind text --page 1 --all).elements.pages | Measure-Object -Maximum).Maximum
        $null = Drive infer --kind item --background jei:output_slot --item minecraft:acacia_fence --count 3
        $null = Drive key --key page_down
        Check-Page 2 $total
        $null = Drive key --key page_down
        Check-Page 3 $total
        $null = Drive key --key escape
        Search-Items "#logs" -Clear
        Check-Items 56
        $null = Drive infer --op hover --center --kind item --item minecraft:oak_log
        $null = Drive key --key a
        Check-Items 2 --item minecraft:oak_log
        Click-Sprite jei:icons/bookmark_button_enabled
        Check-Items 1 --item minecraft:oak_log
        Click-Sprite jei:icons/bookmark_button_disabled
        Check-Items 2 --item minecraft:oak_log
        Click-Sprite jei:icons/history_button_disabled
        Check-Items 1 --item minecraft:diamond_pickaxe
        Click-Sprite jei:icons/history_button_enabled
        Check-Items 0 --item minecraft:diamond_pickaxe
        Open-Config
        $null = Drive text --label-key $config --text history
        $inputBox = (Drive infer --label-key $config).element
        Check ($inputBox.value -eq "history" -and $inputBox.narration.Contains("history")) "config search and narration"
        $null = Drive key --key escape
        $null = Drive infer --label-key container.chest
        $null = Drive key --key escape
        $null = Drive command --command "setblock 0 100 2 air"
        Wait-Sync minecraft:air
        $null = Drive give --item mekanism:enrichment_chamber --slot 0
        Wait-Sync hand
        $null = Drive place --x 0 --y 100 --z 2 --block mekanism:enrichment_chamber
        Wait-Sync mekanism:enrichment_chamber
        $null = Drive command --command "item replace entity @p hotbar.0 with minecraft:sand"
        $null = Drive command --command "item replace entity @p hotbar.1 with minecraft:redstone_block 20"
        $null = Drive interact --target block --x 0 --y 100 --z 2
        $null = Drive infer --kind sprite --sprite mekanism:redstone_control/disabled
        Click-Sprite mekanism:redstone_control/disabled
        $null = Drive infer --kind sprite --sprite mekanism:redstone_control/high
        Move-Stack minecraft:sand
        Move-Stack minecraft:redstone_block
        $charged = Wait-Machine { param($s) $s.energy_container.stored -eq 900 }
        Check ($charged.control_type -eq "high" -and $charged.progress -eq 0 -and $charged.items[0].stored.type.id -eq "minecraft:sand") "sand, high, 900"
        Click-Sprite mekanism:redstone_control/high
        $null = Drive infer --kind sprite --sprite mekanism:redstone_control/low
        $paused = Wait-Machine { param($s) $s.progress -eq 180 }
        Check ($paused.control_type -eq "low" -and !$paused.energy_container) "low, 180, empty"
        $null = Drive command --command "item replace entity @p hotbar.1 with minecraft:redstone_block 3"
        Move-Stack minecraft:redstone_block
        $done = Wait-Machine { param($s) $s.progress -eq 0 -and $s.energy_container.stored -eq 35 }
        $output = (Drive infer --kind slot --inventory menu --item minecraft:gravel).element
        Check ($output.item -eq "minecraft:gravel" -and $output.count -eq 1 -and
            $done.items[0].container -eq 1 -and $done.items[0].stored.type.id -eq $output.item -and
            $done.items[0].stored.amount -eq $output.count) "gravel, 35"
    } finally { $null = Drive stop }
} finally {
    $env:MCE2E_MODS_DIR = $previous
    $env:MCE2E_LANGUAGE = $language
    Pop-Location
}
