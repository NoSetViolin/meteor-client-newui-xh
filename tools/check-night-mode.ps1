param([int]$BenchmarkSeconds = 0)
$ErrorActionPreference = 'Stop'
$nightProject = Split-Path $PSScriptRoot -Parent
$nightDependencies = Join-Path $nightProject 'build/ui-shader-check'
New-Item -ItemType Directory -Force -Path $nightDependencies | Out-Null
$nightClasspath = @()
foreach ($nightLibrary in @('lwjgl', 'lwjgl-glfw', 'lwjgl-opengl')) {
    foreach ($nightClassifier in @($(if ($nightLibrary -eq 'lwjgl') { '-unsafe' } else { '' }), '-natives-windows')) {
        $nightArtifact = "$nightLibrary-3.4.1$nightClassifier.jar"
        $nightDestination = Join-Path $nightDependencies $nightArtifact
        if (-not (Test-Path -LiteralPath $nightDestination)) {
            Invoke-WebRequest -Uri "https://repo.maven.apache.org/maven2/org/lwjgl/$nightLibrary/3.4.1/$nightArtifact" -OutFile $nightDestination
        }
        $nightClasspath += $nightDestination
    }
}
$nightJoml = Join-Path $nightDependencies 'joml-1.10.9.jar'
if (-not (Test-Path -LiteralPath $nightJoml)) {
    Invoke-WebRequest -Uri 'https://repo.maven.apache.org/maven2/org/joml/joml/1.10.9/joml-1.10.9.jar' -OutFile $nightJoml
}
$nightClasspath += $nightJoml
Push-Location $nightProject
try {
    & java --enable-native-access=ALL-UNNAMED -cp ($nightClasspath -join ';') tools/NightModeShaderCheck.java $BenchmarkSeconds
    if ($LASTEXITCODE -ne 0) { throw "NightMode checks failed ($LASTEXITCODE)." }
    & java --enable-native-access=ALL-UNNAMED -cp (($nightClasspath + (Join-Path $nightProject 'build/classes/java/main')) -join ';') tools/NightAuroraShaderCheck.java
    if ($LASTEXITCODE -ne 0) { throw "Aurora checks failed ($LASTEXITCODE)." }
} finally {
    Pop-Location
}
