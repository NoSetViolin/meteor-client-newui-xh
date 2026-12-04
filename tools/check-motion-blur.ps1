$ErrorActionPreference = 'Stop'
$motionProject = Split-Path $PSScriptRoot -Parent
$motionDependencies = Join-Path $motionProject 'build/ui-shader-check'
New-Item -ItemType Directory -Force -Path $motionDependencies | Out-Null
$motionClasspath = @()
foreach ($motionLibrary in @('lwjgl', 'lwjgl-glfw', 'lwjgl-opengl')) {
    foreach ($motionClassifier in @($(if ($motionLibrary -eq 'lwjgl') { '-unsafe' } else { '' }), '-natives-windows')) {
        $motionArtifact = "$motionLibrary-3.4.1$motionClassifier.jar"
        $motionDestination = Join-Path $motionDependencies $motionArtifact
        if (-not (Test-Path -LiteralPath $motionDestination)) {
            Invoke-WebRequest -Uri "https://repo.maven.apache.org/maven2/org/lwjgl/$motionLibrary/3.4.1/$motionArtifact" -OutFile $motionDestination
        }
        $motionClasspath += $motionDestination
    }
}
$motionJoml = Join-Path $motionDependencies 'joml-1.10.9.jar'
if (-not (Test-Path -LiteralPath $motionJoml)) {
    Invoke-WebRequest -Uri 'https://repo.maven.apache.org/maven2/org/joml/joml/1.10.9/joml-1.10.9.jar' -OutFile $motionJoml
}
$motionClasspath += $motionJoml
Push-Location $motionProject
try {
    & java --enable-native-access=ALL-UNNAMED -cp ($motionClasspath -join ';') tools/MotionBlurShaderCheck.java
    if ($LASTEXITCODE -ne 0) { throw "MotionBlur checks failed ($LASTEXITCODE)." }
} finally {
    Pop-Location
}
