[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)]
    [string]$ApkPath,

    [Parameter(Mandatory = $true)]
    [string]$WatchIp,

    [Parameter(Mandatory = $true)]
    [int]$ConnectPort,

    [int]$PairPort,

    [string]$PairCode,

    [string]$SyncUrl
)

$ErrorActionPreference = "Stop"
$packageName = "com.amalon.robotroutine"

function Invoke-Adb {
    param([Parameter(Mandatory = $true)][string[]]$Arguments)

    & adb @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "Az adb parancs hibával tért vissza ($LASTEXITCODE): adb $($Arguments -join ' ')"
    }
}

if (-not (Get-Command adb -ErrorAction SilentlyContinue)) {
    Write-Host "Az adb nem található. Telepítsd ezzel: winget install Google.PlatformTools" -ForegroundColor Red
    exit 1
}

if (-not (Test-Path -LiteralPath $ApkPath -PathType Leaf)) {
    throw "Az APK nem található: $ApkPath"
}

if (($PairPort -gt 0) -xor (-not [string]::IsNullOrWhiteSpace($PairCode))) {
    throw "A vezeték nélküli párosításhoz a -PairPort és a -PairCode paramétert együtt add meg."
}

if ($PairPort -gt 0) {
    Write-Host "Párosítás indítása..."
    Invoke-Adb @("pair", "$($WatchIp):$PairPort", $PairCode)
    Write-Host "Párosítás kész."
}

Write-Host "Kapcsolódás az órához..."
Invoke-Adb @("connect", "$($WatchIp):$ConnectPort")
Write-Host "Kapcsolat létrejött."

Write-Host "APK telepítése..."
Invoke-Adb @("install", "-r", $ApkPath)
Write-Host "APK telepítve."

Write-Host "Energiatakarékossági kivétel beállítása..."
Invoke-Adb @("shell", "dumpsys", "deviceidle", "whitelist", "+$packageName")
Write-Host "Pontos riasztás engedélyezése..."
Invoke-Adb @("shell", "appops", "set", $packageName, "SCHEDULE_EXACT_ALARM", "allow")
Write-Host "Teljes képernyős riasztás engedélyezése..."
Invoke-Adb @("shell", "appops", "set", $packageName, "USE_FULL_SCREEN_INTENT", "allow")
Write-Host "Értesítések engedélyezése..."
Invoke-Adb @("shell", "pm", "grant", $packageName, "android.permission.POST_NOTIFICATIONS")

if (-not [string]::IsNullOrWhiteSpace($SyncUrl)) {
    Write-Host "Szinkronizálási URL beállítása..."
    Invoke-Adb @(
        "shell", "am", "start", "-n", "$packageName/.MainActivity",
        "--es", "sync_url", $SyncUrl
    )
    Write-Host "Szinkronizálási URL átadva az órának."
}

Write-Host "A Robot Rutin telepítése és beállítása befejeződött."
