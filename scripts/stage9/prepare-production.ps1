#requires -Version 7.4
param([string] $Java = 'java.exe')

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
if (!$IsWindows -or [Runtime.InteropServices.RuntimeInformation]::OSArchitecture -ne 'X64') {
    throw 'Windows x64 is required'
}
$Java = (Get-Command $Java -CommandType Application).Source
if ((& $Java -version 2>&1 | Out-String) -notmatch 'version "25[."]') { throw 'Java 25 is required' }

$repo = (Resolve-Path "$PSScriptRoot/../..").Path
$root = "$repo/artifacts/production9"
$client = "$root/client"
$mc = '26.4.1'
$version = '26.4.1.5-beta'
$neo = "neoforge-$version"
$libraries = "$client/libraries"
$vanilla = "$client/versions/$mc/$mc"
$profile = "$client/versions/$neo/$neo.json"

function Assert-Hash($file, $expected, $algorithm = 'SHA1') {
    if ((Get-FileHash -LiteralPath $file -Algorithm $algorithm).Hash -ne $expected) {
        throw "Hash mismatch: $(Split-Path $file -Leaf)"
    }
}

$null = New-Item -ItemType Directory -Force $client
if (!(Test-Path -LiteralPath $profile)) {
    $installer = "$root/installer.jar"
    if (!(Test-Path -LiteralPath $installer)) {
        Invoke-WebRequest "https://maven.neoforged.net/releases/net/neoforged/neoforge/$version/$neo-installer.jar" -OutFile $installer
    }
    Assert-Hash $installer dc46bd565faaaaba090e622605b532739720dd5fc05ce8a8018dc8efefcbaa1e SHA256
    Set-Content -LiteralPath "$client/launcher_profiles.json" -Value '{"profiles":{}}'
    $envVars = @{ APPDATA=$root; LOCALAPPDATA=$root; USERPROFILE=$root; JAVA_TOOL_OPTIONS=$null; JDK_JAVA_OPTIONS=$null; _JAVA_OPTIONS=$null }
    $proc = Start-Process $Java -WorkingDirectory $root -NoNewWindow -Wait -PassThru -Environment $envVars `
        -ArgumentList '-Duser.home=. -jar installer.jar --installClient client' `
        -RedirectStandardOutput "$root/install.log" -RedirectStandardError "$root/install.err"
    if ($proc.ExitCode -ne 0) { throw 'NeoForge installation failed; see artifacts/production9/install.log and install.err' }
}

Assert-Hash "$vanilla.json" 2e78ccd27d8b41f8450ba452a9d47689ee544578
Assert-Hash $profile ed4eb5cbcc2d7a7f95b2824636749487bba2bbbe
$base = Get-Content -Raw -LiteralPath "$vanilla.json" | ConvertFrom-Json
$loader = Get-Content -Raw -LiteralPath $profile | ConvertFrom-Json
Assert-Hash "$vanilla.jar" $base.downloads.client.sha1
foreach ($artifact in 'minecraft-client-patched', 'neoforge') {
    $suffix = $artifact -eq 'neoforge' ? '-universal' : ''
    if (!(Test-Path -LiteralPath "$libraries/net/neoforged/$artifact/$version/$artifact-$version$suffix.jar")) {
        throw "Missing installed $artifact"
    }
}

$props = Get-Content -Raw -LiteralPath "$repo/packages/agent-client/build/moddev/minecraft_assets.properties" | ConvertFrom-StringData
$assets = $props.assets_root.Replace('\', '/')
if ($assets -notlike '*/neoformruntime/assets') { throw 'Expected the NeoFormRuntime assets cache' }
Assert-Hash "$assets/indexes/$($base.assetIndex.id).json" $base.assetIndex.sha1

$cp = foreach ($lib in ($loader.libraries + $base.libraries)) {
    if ($lib.rules -and $lib.rules.os.name -notcontains 'windows') { continue }
    if ($lib.name.EndsWith('-arm64')) { continue }
    $download = $lib.downloads.artifact
    $file = "$libraries/$($download.path)"
    if (!(Test-Path -LiteralPath $file)) {
        $null = New-Item -ItemType Directory -Force (Split-Path $file)
        Invoke-WebRequest $download.url -OutFile $file
    }
    Assert-Hash $file $download.sha1
    $file
}
$cp = ($cp + "$vanilla.jar" | Select-Object -Unique) -join ';'

$launch = @(
    '-Xmx4G', '-Duser.home=.', '-XX:StackShadowPages=32', '--enable-native-access=ALL-UNNAMED'
    '--add-exports', 'java.base/jdk.internal.misc=ALL-UNNAMED'
    '-Djava.library.path=./natives/java', '-Djna.tmpdir=./natives/jna'
    '-Dorg.lwjgl.system.SharedLibraryExtractPath=./natives/lwjgl', '-Dio.netty.native.workdir=./natives/netty'
    foreach ($arg in $loader.arguments.jvm) { $arg.Replace('${library_directory}', $libraries) }
    '-cp', $cp, $loader.mainClass
    '--username', 'Stage9', '--uuid', '00000000-0000-4000-8000-000000000009', '--accessToken', '0'
    '--version', $neo, '--versionType', 'release', '--gameDir', '.'
    '--assetsDir', $assets, '--assetIndex', $base.assetIndex.id
    $loader.arguments.game
)
$launch | ForEach-Object { '"' + $_.Replace('\', '/') + '"' } | Set-Content -Encoding utf8NoBOM -LiteralPath "$root/client.args"
Write-Host "Prepared artifacts/production9/client.args for $($loader.mainClass)"
