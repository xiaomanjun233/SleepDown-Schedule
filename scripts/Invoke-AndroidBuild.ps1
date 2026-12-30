param([Parameter(ValueFromRemainingArguments = $true)][string[]]$BuildArguments)
$ErrorActionPreference = 'Stop'
$buildRoot = Split-Path $PSScriptRoot -Parent
$env:GRADLE_USER_HOME = 'D:\gradle-home'
# Keep native test/JNI paths short on Windows; test names add their own nested directories.
$env:TEMP = 'D:\sd-tmp'
$env:TMP = $env:TEMP
New-Item -ItemType Directory -Path $env:GRADLE_USER_HOME, $env:TEMP -Force | Out-Null
if (!$env:JAVA_HOME) { $env:JAVA_HOME = 'D:\Android studio\JDK' }
Push-Location $buildRoot
try {
    & (Join-Path $buildRoot 'gradlew.bat') @BuildArguments
    $exitCode = $LASTEXITCODE
    $builtRelease = $BuildArguments | Where-Object { $_ -match '(^|:)assembleRelease$' }
    $releaseApk = Join-Path $buildRoot 'app\build\outputs\apk\release\app-release.apk'
    $sizeScript = Join-Path $buildRoot 'scripts\report_apk_size.py'
    $baselineJson = Join-Path $buildRoot 'scripts\apk-size-baseline.json'
    if ($exitCode -eq 0 -and $builtRelease -and (Test-Path $releaseApk) -and (Test-Path $sizeScript)) {
        $pythonCmd = Get-Command py -ErrorAction SilentlyContinue
        if ($pythonCmd) {
            $reportArgs = @('-3', '-B', $sizeScript, $releaseApk)
            if (Test-Path $baselineJson) { $reportArgs += @('--baseline', $baselineJson) }
            & $pythonCmd.Source @reportArgs
        }
    }
    exit $exitCode
} finally { Pop-Location }
