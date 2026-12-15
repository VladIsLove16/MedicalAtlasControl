param(
    [Parameter(Mandatory=$true)][ValidateSet("eager","lazy")][string]$Mode,
    [Parameter(Mandatory=$true)][ValidateRange(1,100)][int]$Run,
    [string]$Adb = "adb",
    [string]$OutDir = "performance-results"
)
$ErrorActionPreference = "Stop"
$pkg = "com.example.medicalatlascontrol"
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null
$prefix = Join-Path $OutDir "$Mode-$Run"
& $Adb shell dumpsys gfxinfo $pkg reset | Out-Null
if ($LASTEXITCODE -ne 0) { throw "adb reset failed" }
Read-Host "Select $Mode, perform the agreed scrolling sequence, then press Enter"
& $Adb shell dumpsys gfxinfo $pkg | Set-Content -Encoding UTF8 "$prefix-gfxinfo.txt"
if ($LASTEXITCODE -ne 0) { throw "gfxinfo failed" }
& $Adb shell dumpsys meminfo $pkg | Set-Content -Encoding UTF8 "$prefix-meminfo.txt"
if ($LASTEXITCODE -ne 0) { throw "meminfo failed" }
& $Adb shell getprop ro.build.version.sdk | Set-Content -Encoding UTF8 "$prefix-api.txt"
& $Adb logcat -d -s "AtlasPerf:I" "*:S" | Set-Content -Encoding UTF8 "$prefix-layout.txt"
git rev-parse HEAD | Set-Content -Encoding UTF8 "$prefix-commit.txt"
Write-Host "Saved $prefix-*"
