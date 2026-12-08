$ErrorActionPreference = "Stop"

$repoRoot = Split-Path -Parent $PSScriptRoot
Push-Location $repoRoot
try {
    Write-Host "=== 1. Executando testes do servidor e das skills (Node.js) ==="
    $env:PROFESSOR_AI_AUTO_REFRESH = "0"
    node --test tests/server/*.test.js
    if ($LASTEXITCODE -ne 0) {
        exit $LASTEXITCODE
    }

    Write-Host ""
    Write-Host "=== 2. Executando testes unitários do aplicativo Android (JUnit) ==="
    if (-not $env:ANDROID_HOME -and (Test-Path "$env:LOCALAPPDATA\Android\Sdk")) {
        $env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
    }
    .\gradlew.bat testDebugUnitTest
    if ($LASTEXITCODE -ne 0) {
        exit $LASTEXITCODE
    }

    Write-Host ""
    Write-Host "Todos os testes do servidor e do aplicativo Android passaram!"
} finally {
    Pop-Location
}
