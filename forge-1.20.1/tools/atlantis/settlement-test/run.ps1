param(
    [ValidateSet('controlled','rise','discover','full','extra_large_full','warm_reef','reverse','concurrent','reload','multiplayer','interactive','loot_tables','loot_open','loot_reload','loot_photo')][string]$Mode = 'controlled',
    [long]$Seed = 42,
    [ValidatePattern('^[a-zA-Z0-9_-]+$')][string]$Series = 'atlantis',
    [ValidateRange(0,65535)][int]$ServerPort = 0
)
$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path (Join-Path $PSScriptRoot '../../..')).Path
$work = Join-Path $repo 'build/atlantis-worldgen'
$networkTest = $Mode -in @('multiplayer','loot_photo')
$server = Join-Path $work $(if ($networkTest) { 'network-server' } else { 'server' })
New-Item -ItemType Directory -Force -Path $server | Out-Null
$eula = Join-Path $server 'eula.txt'
if (!(Test-Path -LiteralPath $eula)) {
    $prior = Get-ChildItem -Path (Join-Path $repo 'build/*/server/eula.txt') |
        Where-Object { (Get-Content -LiteralPath $_.FullName) -contains 'eula=true' } | Select-Object -First 1
    if ($null -eq $prior) { throw "The local test server needs its Minecraft EULA accepted in $eula." }
    Copy-Item -LiteralPath $prior.FullName -Destination $eula
}
$copy = if ($Mode -in @('reverse','concurrent')) { $Mode } else { 'forward' }
if (($networkTest -or $Mode -eq 'interactive') -and $ServerPort -eq 0) { $ServerPort = 25568 }
@(
    "level-name=$Series-$Seed-$copy", "level-seed=$Seed", 'level-type=minecraft:normal', 'generate-structures=true',
    'server-ip=127.0.0.1', "server-port=$ServerPort", 'online-mode=false', 'enable-rcon=false', 'enable-query=false',
    'gamemode=creative', 'difficulty=peaceful', 'spawn-protection=0', 'max-tick-time=-1',
    'view-distance=3', 'simulation-distance=3', 'sync-chunk-writes=false', 'allow-flight=true'
) | Set-Content -LiteralPath (Join-Path $server 'server.properties') -Encoding ASCII
$log = Join-Path $work "$Seed-$Mode.log"
$cache = if ($networkTest) { 'build/atlantis-worldgen/network-cache' } else { 'build/atlantis-worldgen/test-cache' }
Push-Location $repo
try {
    & .\gradlew.bat --offline --console=plain --project-cache-dir $cache "-Datlantis.audit=$Mode" -I tools/atlantis/settlement-test/verify.gradle runServer *> $log
    if ($LASTEXITCODE -ne 0 -or ($Mode -ne 'interactive' -and !(Select-String -LiteralPath $log -SimpleMatch "ATLANTIS_AUDIT_PASS $Mode seed=$Seed" -Quiet))) {
        Get-Content -LiteralPath $log -Tail 28
        throw "Forge audit failed. See $log"
    }
    Select-String -LiteralPath $log -Pattern 'ATLANTIS_(AUDIT_PASS|BUDGET|NATURAL|LIVE)' | ForEach-Object Line
} finally {
    Pop-Location
}
