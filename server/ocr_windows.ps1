param(
    [Parameter(Mandatory = $true)]
    [string]$ImagePath
)

$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [System.Text.UTF8Encoding]::new($false)

function Emit-Json($obj) {
    $obj | ConvertTo-Json -Compress -Depth 4
}

try {
    $resolvedPath = [System.IO.Path]::GetFullPath($ImagePath)
    if (-not [System.IO.File]::Exists($resolvedPath)) {
        Emit-Json @{ ok = $false; error = "Imagem não encontrada: $resolvedPath" }
        exit 1
    }

    Add-Type -AssemblyName System.Runtime.WindowsRuntime

    $null = [Windows.Storage.StorageFile, Windows.Storage, ContentType = WindowsRuntime]
    $null = [Windows.Storage.FileAccessMode, Windows.Storage, ContentType = WindowsRuntime]
    $null = [Windows.Storage.Streams.IRandomAccessStream, Windows.Storage.Streams, ContentType = WindowsRuntime]
    $null = [Windows.Graphics.Imaging.BitmapDecoder, Windows.Graphics.Imaging, ContentType = WindowsRuntime]
    $null = [Windows.Graphics.Imaging.SoftwareBitmap, Windows.Graphics.Imaging, ContentType = WindowsRuntime]
    $null = [Windows.Media.Ocr.OcrEngine, Windows.Media.Ocr, ContentType = WindowsRuntime]
    $null = [Windows.Media.Ocr.OcrResult, Windows.Media.Ocr, ContentType = WindowsRuntime]
    $null = [Windows.Globalization.Language, Windows.Globalization, ContentType = WindowsRuntime]

    $asTaskGeneric = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
        $_.Name -eq 'AsTask' -and
        $_.GetParameters().Count -eq 1 -and
        $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1'
    })[0]

    function Await-WinRt($WinRtTask, [Type]$ResultType) {
        $asTask = $asTaskGeneric.MakeGenericMethod($ResultType)
        $netTask = $asTask.Invoke($null, @($WinRtTask))
        $netTask.Wait(-1) | Out-Null
        return $netTask.Result
    }

    $lang = [Windows.Globalization.Language]::new('pt-BR')
    $engine = [Windows.Media.Ocr.OcrEngine]::TryCreateFromLanguage($lang)
    $usedLang = 'pt-BR'
    if ($null -eq $engine) {
        $engine = [Windows.Media.Ocr.OcrEngine]::TryCreateFromUserProfileLanguages()
        $usedLang = 'user-profile'
    }
    if ($null -eq $engine) {
        Emit-Json @{ ok = $false; error = 'Nenhum idioma OCR disponível no Windows.' }
        exit 1
    }

    $storageFile = Await-WinRt ([Windows.Storage.StorageFile]::GetFileFromPathAsync($resolvedPath)) ([Windows.Storage.StorageFile])
    $stream = Await-WinRt ($storageFile.OpenAsync([Windows.Storage.FileAccessMode]::Read)) ([Windows.Storage.Streams.IRandomAccessStream])
    try {
        $decoder = Await-WinRt ([Windows.Graphics.Imaging.BitmapDecoder]::CreateAsync($stream)) ([Windows.Graphics.Imaging.BitmapDecoder])
        $softwareBitmap = Await-WinRt ($decoder.GetSoftwareBitmapAsync()) ([Windows.Graphics.Imaging.SoftwareBitmap])
        try {
            $ocrResult = Await-WinRt ($engine.RecognizeAsync($softwareBitmap)) ([Windows.Media.Ocr.OcrResult])
            $lines = @()
            if ($ocrResult -and $ocrResult.Lines) {
                foreach ($line in $ocrResult.Lines) {
                    $lineText = [string]$line.Text
                    if ($lineText -and $lineText.Trim()) {
                        $lines += $lineText.Trim()
                    }
                }
            }
            $finalText = ($lines -join "`n").Trim()
            if (-not $finalText -and $ocrResult -and $ocrResult.Text) {
                $finalText = ([string]$ocrResult.Text).Trim()
            }
            Emit-Json @{
                ok = $true
                language = $usedLang
                text = $finalText
            }
            exit 0
        } finally {
            if ($softwareBitmap) { $softwareBitmap.Dispose() }
        }
    } finally {
        if ($stream) { $stream.Dispose() }
    }
} catch {
    Emit-Json @{
        ok = $false
        error = ($_.Exception.Message | Out-String).Trim()
    }
    exit 1
}
