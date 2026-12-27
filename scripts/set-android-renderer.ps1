# SPDX-License-Identifier: GPL-2.0-or-later
<#
.SYNOPSIS
Choose the graphics driver for OBS Android and check which one libobs loaded.
.EXAMPLE
.\scripts\set-android-renderer.ps1 -Renderer Vulkan -Restart
.EXAMPLE
.\scripts\set-android-renderer.ps1 -Renderer OpenGLES -Restart
.EXAMPLE
.\scripts\set-android-renderer.ps1 -Renderer Restore -Restart
#>
[CmdletBinding()]
param(
    [ValidateSet('Status', 'Default', 'OpenGLES', 'Vulkan', 'Restore')]
    [string]$Renderer = 'Status',
    [string]$Serial,
    [string]$SdkRoot,
    [switch]$Restart
)

. (Join-Path $PSScriptRoot 'common.ps1')
$packageName = 'org.obsandroid.port'
$packagesKey = 'angle_gl_driver_selection_pkgs'
$valuesKey = 'angle_gl_driver_selection_values'
$adbOnPath = Get-Command adb -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1
$adb = if ($SdkRoot -or -not $adbOnPath) {
    Join-Path (Resolve-AndroidSdk $SdkRoot) 'platform-tools/adb.exe'
} else {
    $adbOnPath.Source
}

function Invoke-RendererAdb {
    param([string[]]$AdbArgs, [int[]]$AllowExit = @(0))
    $output = @(& $adb -s $Serial @AdbArgs)
    if ($LASTEXITCODE -notin $AllowExit) { throw "ADB error: $($AdbArgs -join ' ')" }
    return ($output -join "`n").Trim()
}

function Get-DriverSetting {
    param([string]$Key)
    $value = Invoke-RendererAdb @('shell', 'settings', 'get', 'global', $Key)
    if ($value -ceq 'null') { return $null }
    if ($value -notmatch '^[A-Za-z0-9.,_:-]*$') {
        throw "Unexpected format in $Key. Review the phone's ANGLE configuration."
    }
    return $value
}

function Set-DriverSetting {
    param([string]$Key, $Value)
    if ($null -eq $Value) {
        $null = Invoke-RendererAdb @('shell', 'settings', 'delete', 'global', $Key)
    } else {
        if ($Value -notmatch '^[A-Za-z0-9.,_:-]*$') { throw "Invalid value for $Key." }
        $null = Invoke-RendererAdb @('shell', "settings put global $Key '$Value'")
    }
    if ((Get-DriverSetting $Key) -cne $Value) { throw "Android did not apply the change to $Key." }
}

if ($Renderer -eq 'Status' -and $Restart) { throw '-Restart is only used when changing or restoring the driver.' }
if (-not $Serial) {
    $Serial = (& $adb get-serialno)
    if ($LASTEXITCODE -ne 0 -or -not $Serial -or $Serial -eq 'unknown') {
        throw 'Connect the phone by ADB. If several devices are connected, specify -Serial.'
    }
}

$rawPackages = Get-DriverSetting $packagesKey
$rawValues = Get-DriverSetting $valuesKey
$packages = [System.Collections.Generic.List[string]]::new()
$values = [System.Collections.Generic.List[string]]::new()
if ($rawPackages) { $packages.AddRange([string[]]($rawPackages -csplit ',')) }
if ($rawValues) { $values.AddRange([string[]]($rawValues -csplit ',')) }
if ($packages.Count -ne $values.Count -or $packages.Contains('')) {
    throw 'The device ANGLE lists do not match. Review them in developer options before changing OBS.'
}
$index = $packages.IndexOf($packageName)
if ($index -ge 0 -and $packages.LastIndexOf($packageName) -ne $index) {
    throw 'There is more than one OBS entry in the device ANGLE options.'
}
$currentChoice = if ($index -ge 0) { $values[$index] }
$forceAngle = (Get-DriverSetting 'angle_gl_driver_all_angle') -ceq '1'
$deviceEgl = Invoke-RendererAdb @('shell', 'getprop', 'ro.hardware.egl')

function Get-ActiveRenderer {
    $pidText = Invoke-RendererAdb @('shell', 'pidof', $packageName) @(0, 1)
    foreach ($appPid in ($pidText -split '\s+' | Where-Object { $_ -match '^\d+$' })) {
        $logs = Invoke-RendererAdb @('logcat', '-d', '--pid', $appPid, '-e',
            'Loading up OpenGL on adapter|OpenGL loaded successfully')
        $lines = @($logs -split "`n" | Select-String 'Loading up OpenGL on adapter|OpenGL loaded successfully')
        if ($lines.Count -lt 2 -or $lines[-1].Line -notmatch 'OpenGL loaded successfully') { continue }
        $driver = $lines[-2].Line.Trim()
        if ($driver -notmatch 'Loading up OpenGL on adapter') { continue }
        return [pscustomobject]@{ Pid = $appPid; Log = $driver }
    }
}

function Show-RendererStatus {
    param($Choice)
    $policy = switch -CaseSensitive ($Choice) {
        'angle' { 'ANGLE (Vulkan)' }
        'native' { 'OpenGL ES nativo' }
        default { 'Predeterminado de Android' }
    }
    Write-Host "$packageName en ${Serial}: $policy solicitado."
    if ($forceAngle) { Write-Warning 'Android tiene ANGLE forzado para todas las apps. Ese ajuste tiene prioridad.' }
    if ($deviceEgl -ceq 'angle' -and $Choice -ceq 'native') {
        Write-Warning 'This Android device uses ANGLE as its system graphics driver. Check the active driver below.'
    }
    $deadline = [DateTime]::UtcNow.AddSeconds(10)
    do {
        $active = Get-ActiveRenderer
        if ($active -or -not $Restart) { break }
        Start-Sleep -Milliseconds 500
    } while ([DateTime]::UtcNow -lt $deadline)
    if (-not $active) {
        Write-Host 'Controlador activo de OBS no confirmado. Abre la app y vuelve a consultar el estado.'
        return
    }
    Write-Host "Controlador activo de OBS (PID $($active.Pid)): $($active.Log)"
    if ($Choice -ceq 'angle' -and ($active.Log -notmatch 'ANGLE' -or $active.Log -notmatch 'Vulkan')) {
        Write-Warning 'OBS still does not confirm Vulkan through ANGLE. Check that the phone provides that driver and restart OBS.'
    } elseif ($Choice -ceq 'native' -and $active.Log -match 'ANGLE') {
        Write-Warning 'OBS sigue usando ANGLE. Reinicia OBS y vuelve a consultar el estado.'
    }
}

if ($Renderer -eq 'Status') {
    Show-RendererStatus $currentChoice
    return
}

$serialKey = $Serial -replace '[^A-Za-z0-9._-]', '_'
$outDir = Join-Path $ProjectRoot 'out/android/renderer'
$snapshotPath = Join-Path $outDir "$serialKey.json"
$snapshot = if (Test-Path -LiteralPath $snapshotPath) {
    Get-Content -LiteralPath $snapshotPath -Raw | ConvertFrom-Json
}
if ($snapshot -and $snapshot.Serial -cne $Serial) { throw 'The configuration snapshot belongs to another device.' }

$newChoice = switch ($Renderer) {
    'Vulkan' { 'angle' }
    'OpenGLES' { 'native' }
    'Default' { if ($index -ge 0) { 'default' } }
    'Restore' {
        if (-not $snapshot) { throw 'No original OBS configuration is saved for this device.' }
        $snapshot.Choice
    }
}

if ($newChoice -cne $currentChoice) {
    if ($null -eq $newChoice) {
        # Some Android versions keep EGL feature overrides in another list using the same indices.
        $features = Get-DriverSetting 'angle_egl_features'
        if ($index -lt ($packages.Count - 1) -and $features -and ($features -csplit ',').Count -gt ($index + 1)) {
            throw 'Removing the OBS entry would shift another app EGL options. Use -Renderer Default to let Android choose.'
        }
        $packages.RemoveAt($index)
        $values.RemoveAt($index)
    } elseif ($index -lt 0) {
        $packages.Add($packageName)
        $values.Add($newChoice)
    } else {
        $values[$index] = $newChoice
    }

    $nextPackages = if ($packages.Count -gt 0) { $packages -join ',' } elseif ($snapshot.PackagesWereEmpty) { '' }
    $nextValues = if ($values.Count -gt 0) { $values -join ',' } elseif ($snapshot.ValuesWereEmpty) { '' }
    if ((Get-DriverSetting $packagesKey) -cne $rawPackages -or (Get-DriverSetting $valuesKey) -cne $rawValues) {
        throw 'The ANGLE configuration changed on the device during the operation. Try again.'
    }
    if (-not $snapshot) {
        New-Item -ItemType Directory -Force -Path $outDir | Out-Null
        [pscustomobject]@{
            Serial = $Serial
            Choice = $currentChoice
            PackagesWereEmpty = $rawPackages -ceq ''
            ValuesWereEmpty = $rawValues -ceq ''
        } | ConvertTo-Json | Set-Content -LiteralPath $snapshotPath -Encoding UTF8
    }

    try {
        if ($nextPackages -cne $rawPackages) { Set-DriverSetting $packagesKey $nextPackages }
        if ($nextValues -cne $rawValues) { Set-DriverSetting $valuesKey $nextValues }
    } catch {
        $writeError = $_
        try {
            if ($nextPackages -cne $rawPackages -and (Get-DriverSetting $packagesKey) -ceq $nextPackages) {
                Set-DriverSetting $packagesKey $rawPackages
            }
            if ($nextValues -cne $rawValues -and (Get-DriverSetting $valuesKey) -ceq $nextValues) {
                Set-DriverSetting $valuesKey $rawValues
            }
        } catch { Write-Warning "Could not restore the configuration after the error: $_" }
        throw $writeError
    }
}

if ($Renderer -eq 'Restore') { Remove-Item -LiteralPath $snapshotPath }
if ($Restart) {
    $null = Invoke-RendererAdb @('shell', 'am', 'force-stop', $packageName)
    $launch = Invoke-RendererAdb @('shell', 'am', 'start', '-W', '-n', "$packageName/.LauncherActivity")
    if ($launch -notmatch '(?m)^Status: ok\s*$') { throw "Android could not launch OBS: $launch" }
}
Show-RendererStatus $newChoice
