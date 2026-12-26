#requires -Version 7.4

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
$agent = 'yuu1111/mc-e2e (https://github.com/yuu1111/mc-e2e)'
$root = [IO.Directory]::CreateDirectory("$PSScriptRoot/../artifacts/mods20").FullName

function Assert-Hash($path, $expected) {
    if ((Get-FileHash -LiteralPath $path -Algorithm SHA256).Hash -ne $expected) {
        throw "SHA256 mismatch: $path"
    }
}

function Get-Mod($versionId, $name, $sha256, [switch]$Client) {
    $dir = if ($Client) { [IO.Directory]::CreateDirectory("$root/client").FullName } else { $root }
    $path = Join-Path $dir $name
    if (Test-Path -LiteralPath $path) {
        Assert-Hash $path $sha256
        Write-Host "Verified $name"
        return
    }

    $version = Invoke-RestMethod "https://api.modrinth.com/v2/version/$versionId" -UserAgent $agent
    $files = @($version.files | Where-Object filename -CEQ $name)
    if ($version.id -cne $versionId -or $files.Count -ne 1 -or $files[0].url -notlike 'https://cdn.modrinth.com/*') {
        throw "Unexpected Modrinth response for $versionId ($name)"
    }

    $temp = Join-Path $dir ([IO.Path]::GetRandomFileName())
    try {
        Invoke-WebRequest $files[0].url -UserAgent $agent -OutFile $temp
        Assert-Hash $temp $sha256
        [IO.File]::Move($temp, $path)
        Write-Host "Downloaded and verified $name"
    } finally {
        [IO.File]::Delete($temp)
    }
}

Get-Mod 'dxwMsmOi' 'jei-26.4.1-neoforge-32.5.0.18.jar' 'ae5669105d44e05e694433035717cbc97b38c80b6c3d5a01b141fb9a8fef06fc'
Get-Mod 'AAe7Bgtb' 'Mekanism-26.4.1-10.8.0.89.jar' 'bb24c3d0161b71c16dc74879093edf32034a54d0b23d110e9c571d2ae98a788d'
Get-Mod 'kfdIZlNI' 'mezz_config-26.4.1-neoforge-0.7.6-standalone.jar' '28bf391066c7a8f7ee14da007f3022d33f1f4425934c5a720c17b97dd6fbaedf'
Get-Mod '8dIqO7e8' 'mezz_config_gui-26.4.1-neoforge-mc26.4.1-0.6.8.jar' '8c1faa77411afc1345d25a30c095444d9d5e16a41ca7a2bf2993cf16fd78925a' -Client
