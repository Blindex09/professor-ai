$ErrorActionPreference = "Stop"

Write-Host "Iniciando o servidor do Professor AI..."
Write-Host "Certifique-se de ja ter executado 'gemini' uma vez para entrar na sua conta Google."
Write-Host ""

node "$PSScriptRoot\index.js"
