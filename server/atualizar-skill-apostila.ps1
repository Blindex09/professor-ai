param(
    [Parameter(Mandatory = $true)]
    [string]$Grade,

    [Parameter(Mandatory = $true)]
    [string]$Subject,

    [string]$File = "",
    [string]$Url = "",
    [string]$Source = "Apostila Oficial",
    [string]$Title = "",
    [string]$Pages = "",

    [ValidateSet("ai", "extract")]
    [string]$Mode = "ai"
)

$ErrorActionPreference = "Stop"

if (-not $File -and -not $Url) {
    Write-Error "Informe -File <caminho> ou -Url <https://...>."
    exit 1
}

$argsList = @(
    "$PSScriptRoot\ingest-apostila.js",
    "--grade", $Grade,
    "--subject", $Subject,
    "--source", $Source,
    "--mode", $Mode
)

if ($File) { $argsList += @("--file", $File) }
if ($Url) { $argsList += @("--url", $Url) }
if ($Title) { $argsList += @("--title", $Title) }
if ($Pages) { $argsList += @("--pages", $Pages) }

& node @argsList
exit $LASTEXITCODE
