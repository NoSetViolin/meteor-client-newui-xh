param(
    [Parameter(Mandatory = $true)][string]$MinecraftHome,
    [Parameter(Mandatory = $true)][string]$Version,
    [Parameter(Mandatory = $true)][string]$JavaHome
)
$ErrorActionPreference = 'Stop'
$nightProject = Split-Path $PSScriptRoot -Parent
$nightVersionDir = Join-Path $MinecraftHome "versions/$Version"
$nightVersion = Get-Content -Raw -LiteralPath (Join-Path $nightVersionDir "$Version.json") | ConvertFrom-Json
if ($nightVersion.inheritsFrom) { throw 'Use a complete installed version manifest, without inheritsFrom.' }
if ($nightVersion.mainClass -ne 'net.fabricmc.loader.impl.launch.knot.KnotClient') { throw 'A Fabric version is required.' }
$nightRun = Join-Path $nightProject ('build/night-mode-startup/' + [guid]::NewGuid().ToString('N'))
$nightClasses = Join-Path $nightRun 'fixture'
$nightMods = Join-Path $nightRun 'mods'
New-Item -ItemType Directory -Path $nightClasses, $nightMods -Force | Out-Null

# Resolve only the installed version's Windows libraries; no account/launcher credentials.
$nightClasspath = @()
foreach ($nightLibrary in $nightVersion.libraries) {
    $nightAllowed = -not $nightLibrary.rules
    foreach ($nightRule in $nightLibrary.rules) {
        $nightMatches = (-not $nightRule.os -or -not $nightRule.os.name -or $nightRule.os.name -eq 'windows')
        if ($nightRule.os.arch) { $nightMatches = $nightMatches -and ('amd64' -match $nightRule.os.arch) }
        if ($nightRule.features) { $nightMatches = $false }
        if ($nightMatches) { $nightAllowed = $nightRule.action -eq 'allow' }
    }
    if (-not $nightAllowed) { continue }
    $nightLibraryPath = $nightLibrary.downloads.artifact.path
    if (-not $nightLibraryPath) {
        $nightParts = $nightLibrary.name.Split(':')
        $nightClassifier = if ($nightParts.Length -gt 3) { '-' + $nightParts[3] } else { '' }
        $nightLibraryPath = $nightParts[0].Replace('.', '/') + '/' + $nightParts[1] + '/' + $nightParts[2] + '/' +
            $nightParts[1] + '-' + $nightParts[2] + $nightClassifier + '.jar'
    }
    $nightLibraryFile = Join-Path $MinecraftHome "libraries/$nightLibraryPath"
    if (-not (Test-Path -LiteralPath $nightLibraryFile)) { throw "Missing installed library: $nightLibraryFile" }
    $nightClasspath += $nightLibraryFile
}
$nightGameJar = Join-Path $nightVersionDir "$Version.jar"
if (-not (Test-Path -LiteralPath $nightGameJar)) { throw "Missing game jar: $nightGameJar" }
$nightClasspath += $nightGameJar
$nightMeteorJar = Join-Path $nightProject 'build/libs/meteor-client-26.4-pre-3-local.jar'
Copy-Item -LiteralPath $nightMeteorJar -Destination $nightMods
$nightFabricApi = @(Get-ChildItem -LiteralPath (Join-Path $nightVersionDir 'mods') -Filter 'fabric-api-*.jar')
if ($nightFabricApi.Count -ne 1) { throw 'Expected one installed Fabric API jar.' }
Copy-Item -LiteralPath $nightFabricApi[0].FullName -Destination $nightMods

& (Join-Path $JavaHome 'bin/javac.exe') -cp (($nightClasspath + $nightMeteorJar) -join ';') -d $nightClasses `
    (Join-Path $PSScriptRoot 'NightModeStartupCheck.java')
if ($LASTEXITCODE -ne 0) { throw 'Could not compile startup fixture.' }
@{
    schemaVersion = 1; id = 'night-mode-startup-check'; version = '1.0.0'; environment = 'client'
    entrypoints = @{ client = @('NightModeStartupCheck') }
    depends = @{ 'meteor-client' = '*'; fabricloader = '*' }
} | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $nightClasses 'fabric.mod.json') -Encoding utf8
& (Join-Path $JavaHome 'bin/jar.exe') --create --file (Join-Path $nightMods 'night-mode-startup-check.jar') -C $nightClasses .
if ($LASTEXITCODE -ne 0) { throw 'Could not package startup fixture.' }

@('preferredGraphicsBackend:"vulkan"', 'fullscreen:false', 'maxFps:30', 'renderDistance:2',
    'simulationDistance:5', 'soundCategory_master:0.0') |
    Set-Content -LiteralPath (Join-Path $nightRun 'options.txt') -Encoding utf8
$nightArguments = @(
    '-Xmx2G', '--enable-native-access=ALL-UNNAMED',
    '-cp', ($nightClasspath -join ';'), $nightVersion.mainClass,
    '--username', 'NightModeCheck', '--version', $Version,
    '--gameDir', $nightRun, '--assetsDir', (Join-Path $MinecraftHome 'assets'),
    '--assetIndex', $nightVersion.assetIndex.id, '--uuid', '00000000000000000000000000000001',
    '--accessToken', '0', '--userType', 'legacy', '--width', '854', '--height', '480'
)
$nightArgumentFile = Join-Path $nightRun 'launch.args'
$nightArguments | ForEach-Object { '"' + $_.Replace('\', '/').Replace('"', '\"') + '"' } |
    Set-Content -LiteralPath $nightArgumentFile -Encoding utf8
$nightProcess = Start-Process -FilePath (Join-Path $JavaHome 'bin/java.exe') `
    -ArgumentList ('@"' + $nightArgumentFile + '"') -WorkingDirectory $nightRun -WindowStyle Hidden `
    -RedirectStandardOutput (Join-Path $nightRun 'stdout.log') `
    -RedirectStandardError (Join-Path $nightRun 'stderr.log') -PassThru
[PSCustomObject]@{ ProcessId = $nightProcess.Id; RunDirectory = $nightRun } | ConvertTo-Json -Compress
