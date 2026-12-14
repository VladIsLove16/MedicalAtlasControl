param([switch]$SkipDeviceTests, [string]$Adb = "")
$ErrorActionPreference = "Stop"
Set-Location (Join-Path $PSScriptRoot "..")
$root = (Get-Location).Path
$out = Join-Path $root ("verification-results/" + (Get-Date -Format "yyyyMMdd-HHmmss"))
New-Item -ItemType Directory -Force -Path $out | Out-Null
git rev-parse HEAD | Set-Content -Encoding UTF8 (Join-Path $out "commit.txt")
git status --short | Set-Content -Encoding UTF8 (Join-Path $out "git-status.txt")
function Run-Gradle([string[]]$Tasks, [string]$Log) {
    # Native tools may send ordinary progress to stderr; use the actual exit code.
    $ErrorActionPreference = "Continue"
    & (Join-Path $root "gradlew.bat") @Tasks --console=plain 2>&1 |
        Tee-Object -FilePath (Join-Path $out $Log) | Out-Host
    if ($LASTEXITCODE -ne 0) { throw "Gradle failed; see $out/$Log" }
}
Run-Gradle @("assembleDebug", "testDebugUnitTest") "build-and-unit.txt"
$report = Join-Path $root "app/build/reports/tests/testDebugUnitTest"
if (Test-Path $report) { Copy-Item $report (Join-Path $out "unit-report") -Recurse }
if (-not $SkipDeviceTests) {
    if (-not $Adb) {
        $command = Get-Command adb -ErrorAction SilentlyContinue
        if ($command) { $Adb = $command.Source }
        else {
            $candidates = @()
            if ($env:ANDROID_HOME) { $candidates += (Join-Path $env:ANDROID_HOME "platform-tools/adb.exe") }
            if ($env:ANDROID_SDK_ROOT) { $candidates += (Join-Path $env:ANDROID_SDK_ROOT "platform-tools/adb.exe") }
            if ($env:LOCALAPPDATA) { $candidates += (Join-Path $env:LOCALAPPDATA "Android/Sdk/platform-tools/adb.exe") }
            $Adb = $candidates | Where-Object { Test-Path $_ } | Select-Object -First 1
        }
    }
    if (-not $Adb) { throw "adb not found. Run again with -Adb path or -SkipDeviceTests." }
    $devices = & $Adb devices
    $devices | Set-Content -Encoding UTF8 (Join-Path $out "devices.txt")
    if (@($devices | Where-Object { $_ -match "\sdevice$" }).Count -ne 1) {
        throw "Connect exactly one authorized emulator/device and run again."
    }
    Run-Gradle @("connectedDebugAndroidTest") "device-tests.txt"
    $report = Join-Path $root "app/build/reports/androidTests/connected/debug"
    if (Test-Path $report) { Copy-Item $report (Join-Path $out "device-report") -Recurse }
}
$apk = Join-Path $root "app/build/outputs/apk/debug/app-debug.apk"
if (Test-Path $apk) {
    Copy-Item $apk $out
    Get-FileHash $apk | Format-List | Out-String | Set-Content (Join-Path $out "apk-sha256.txt")
}
Write-Host "Verification artifacts: $out"
if ($SkipDeviceTests) { Write-Host "Device tests SKIPPED by request." }
