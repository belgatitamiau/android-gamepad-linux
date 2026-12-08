#Requires -Version 5.1
<#
    KairoPad launcher for Windows.

    Mirrors server/start.sh: finds a Python >= 3.11, creates the virtual
    environment, installs the Windows dependencies, starts the server and
    opens the dashboard. Called by KairoPad.bat at the repo root.

    Options:
      -Firewall              add the inbound Windows Firewall rule
      -NoBrowser             do not open the dashboard automatically
#>
param(
    [switch]$Firewall,
    [switch]$NoBrowser
)

$ErrorActionPreference = 'Continue'

$serverDir = $PSScriptRoot
$repoDir = Split-Path -Parent $serverDir
$venvDir = Join-Path $serverDir '.venv'
$venvPy = Join-Path $venvDir 'Scripts\python.exe'
$serverPy = Join-Path $serverDir 'server.py'
$requirements = Join-Path $serverDir 'requirements-windows.txt'
$portFile = Join-Path ([System.IO.Path]::GetTempPath()) 'gamepad-bridge-port'

function Write-Title($text) {
    Write-Host ''
    Write-Host '========================================' -ForegroundColor Cyan
    Write-Host "  $text" -ForegroundColor Cyan
    Write-Host '========================================' -ForegroundColor Cyan
}

function Exit-WithMessage($message) {
    Write-Host ''
    Write-Host $message -ForegroundColor Red
    Write-Host ''
    Read-Host 'Press Enter to exit'
    exit 1
}

# ---------------------------------------------------------------- Python ----
# py.exe is the official launcher; plain python.exe covers Store/Git installs.
$python = $null
$pythonArgs = @()
$pythonVersion = $null
$candidates = @(
    @{ Exe = 'py'; Args = @('-3.13') },
    @{ Exe = 'py'; Args = @('-3.12') },
    @{ Exe = 'py'; Args = @('-3.11') },
    @{ Exe = 'py'; Args = @('-3') },
    @{ Exe = 'python'; Args = @() },
    @{ Exe = 'python3'; Args = @() }
)
foreach ($candidate in $candidates) {
    $command = Get-Command $candidate.Exe -ErrorAction SilentlyContinue
    if (-not $command) { continue }
    $argsForThis = $candidate.Args
    try {
        $version = & $command.Source @argsForThis -c "import sys;print('%d.%d' % sys.version_info[:2])" 2>$null
    } catch {
        continue
    }
    if ($LASTEXITCODE -ne 0 -or -not $version) { continue }
    $parts = "$version".Trim().Split('.')
    if ($parts.Length -lt 2) { continue }
    if ([int]$parts[0] -eq 3 -and [int]$parts[1] -ge 11) {
        $python = $command.Source
        $pythonArgs = $argsForThis
        $pythonVersion = "$version".Trim()
        break
    }
}

if (-not $python) {
    Exit-WithMessage @'
ERROR: Python 3.11 or newer is required.
Download it from https://www.python.org/downloads/windows/
and tick "Add python.exe to PATH" during the install.
'@
}

# ------------------------------------------------------------------ venv ----
# A .venv created on Linux (bin/python3) or by another Python is rebuilt.
if ((Test-Path $venvDir) -and -not (Test-Path $venvPy)) {
    Write-Host 'Existing virtual environment is not usable here, recreating...'
    Remove-Item -Recurse -Force $venvDir
}
if (-not (Test-Path $venvPy)) {
    Write-Host "Creating virtual environment with Python $pythonVersion..."
    & $python @pythonArgs -m venv $venvDir
    if ($LASTEXITCODE -ne 0) { Exit-WithMessage 'ERROR: could not create the virtual environment.' }
}

# ------------------------------------------------------------- packages ----
# Probe without importing: a failing import prints a traceback on stderr and
# PowerShell 5.1 turns that into an error record.
$probe = & $venvPy -c "import importlib.util as u; print('ok' if all(u.find_spec(m) for m in ('qrcode','PIL','vgamepad')) else 'missing')" 2>$null
if ("$probe".Trim() -ne 'ok') {
    Write-Host 'Installing dependencies...'
    # vgamepad's setup.py runs the ViGEmBus MSI when the driver is missing.
    # Keep pip quiet; the server installs the driver itself with a UAC prompt.
    $env:VGAMEPAD_SKIP_VIGEMBUS_INSTALL = 'true'
    & $venvPy -m pip install --quiet --upgrade pip
    & $venvPy -m pip install --quiet -r $requirements
    if ($LASTEXITCODE -ne 0) {
        Exit-WithMessage 'ERROR: could not install the Python dependencies. Check your internet connection.'
    }
    Write-Host 'Dependencies installed.'
}

# ------------------------------------------------------------- firewall ----
# Off by default: Windows already prompts for python.exe the first time it
# listens, and most machines end up with a rule that way. -Firewall is the
# explicit fallback for when the phone cannot connect.
function Test-KairoPadRule {
    netsh advfirewall firewall show rule name="KairoPad" *> $null
    return ($LASTEXITCODE -eq 0)
}

if ($Firewall) {
    # The venv python.exe is a launcher that spawns the base interpreter as a
    # child, and that child is the process that owns the sockets. The rule has
    # to name it, not the venv shim.
    $basePy = (& $venvPy -c "import sys; print(getattr(sys, '_base_executable', sys.executable))" 2>$null)
    if (-not $basePy) { $basePy = $venvPy }
    $basePy = "$basePy".Trim()

    if (Test-KairoPadRule) {
        Write-Host 'Firewall rule already present.' -ForegroundColor Green
    } else {
        Write-Host ''
        Write-Host 'Adding the Windows Firewall rule for private and domain networks.' -ForegroundColor Yellow
        Write-Host 'It asks for administrator once.' -ForegroundColor Yellow
        # Start-Process -Verb RunAs mangles arguments that contain quotes, so
        # the command goes into a temporary .cmd file instead.
        $ruleScript = Join-Path ([System.IO.Path]::GetTempPath()) 'kairopad-firewall.cmd'
        $ruleLines = @(
            '@echo off',
            'netsh advfirewall firewall add rule name="KairoPad" dir=in action=allow program="' + $basePy + '" enable=yes profile=private,domain',
            'exit /b %errorlevel%'
        )
        try {
            Set-Content -Path $ruleScript -Value $ruleLines -Encoding ASCII
            Start-Process -FilePath $ruleScript -Verb RunAs -Wait
            if (Test-KairoPadRule) {
                Write-Host 'Firewall rule added.' -ForegroundColor Green
            } else {
                Write-Host 'The firewall rule was not added (elevation declined?).' -ForegroundColor Yellow
            }
        } catch {
            Write-Host 'The firewall rule was not added (elevation declined?).' -ForegroundColor Yellow
        } finally {
            Remove-Item $ruleScript -ErrorAction SilentlyContinue
        }
    }
}

# --------------------------------------------------------------- server ----
Write-Title 'KairoPad'

# Double-clicking twice should not fight for the ports: if a server is
# already answering, just reopen its dashboard.
if (Test-Path $portFile) {
    $existingPort = (Get-Content $portFile -Raw).Trim()
    if ($existingPort) {
        try {
            $probe = Invoke-WebRequest -Uri "http://127.0.0.1:$existingPort/api/state" -UseBasicParsing -TimeoutSec 2
            if ($probe.StatusCode -eq 200) {
                Write-Host "KairoPad is already running on port $existingPort."
                if (-not $NoBrowser) {
                    Start-Process "http://127.0.0.1:$existingPort/" | Out-Null
                }
                Write-Host 'Opening the dashboard. Close the running window to stop the server.'
                Start-Sleep -Seconds 2
                exit 0
            }
        } catch {
            # Stale port file from a window that was closed the hard way.
        }
    }
}

Remove-Item $portFile -ErrorAction SilentlyContinue
Write-Host 'Starting the server...'

# The server logs to a file instead of this console: a console in QuickEdit
# (any click-drag inside it) blocks the next print and freezes the whole
# process, input included.
$logFile = Join-Path ([System.IO.Path]::GetTempPath()) 'kairopad-server.log'
$errFile = Join-Path ([System.IO.Path]::GetTempPath()) 'kairopad-server.err.log'
Remove-Item $logFile, $errFile -ErrorAction SilentlyContinue

$proc = Start-Process -FilePath $venvPy `
    -ArgumentList @('-u', $serverPy) `
    -WorkingDirectory $repoDir `
    -NoNewWindow -PassThru `
    -RedirectStandardOutput $logFile `
    -RedirectStandardError $errFile

$httpPort = $null
for ($attempt = 0; $attempt -lt 40; $attempt++) {
    Start-Sleep -Milliseconds 500
    if ($proc.HasExited) { break }
    if (Test-Path $portFile) {
        $httpPort = (Get-Content $portFile -Raw).Trim()
        if ($httpPort) { break }
    }
}

if (-not $httpPort) {
    Remove-Item $portFile -ErrorAction SilentlyContinue
    if (Test-Path $errFile) {
        $tail = Get-Content $errFile -Tail 15 -ErrorAction SilentlyContinue
        if ($tail) {
            Write-Host ''
            Write-Host '--- last errors from the server ---' -ForegroundColor Yellow
            $tail | ForEach-Object { Write-Host $_ }
        }
    }
    if ($proc.HasExited) {
        Exit-WithMessage "ERROR: the server exited with code $($proc.ExitCode). Log: $logFile"
    }
    Exit-WithMessage "ERROR: the server did not start within 20 seconds. Log: $logFile"
}

$localIp = 'localhost'
try {
    $config = Get-NetIPConfiguration -ErrorAction Stop |
        Where-Object { $_.IPv4DefaultGateway -ne $null } |
        Select-Object -First 1
    if ($config -and $config.IPv4Address -and $config.IPv4Address.IPAddress) {
        $localIp = $config.IPv4Address.IPAddress
    }
} catch {
    # Get-NetIPConfiguration is missing on old builds; localhost still works.
}

# The server is the single source of truth for the pairing address; do not
# guess it from the adapters here (a VPN would win).
$pairAddr = $null
try {
    $pairAddr = (Invoke-RestMethod -Uri "http://127.0.0.1:$httpPort/api/pair" -TimeoutSec 3).addr
} catch { }
if (-not $pairAddr) { $pairAddr = "${localIp}:60001" }

Write-Host ''
Write-Host "  KairoPad - dashboard http://$($localIp):$httpPort" -ForegroundColor Cyan
Write-Host "  Scan with the phone app: $pairAddr" -ForegroundColor Cyan

# The QR is ~14 rows now and a default console shows 30, so the block stays short.
# Half blocks ('▀▄█') fill the cell, so the code looks solid instead of a grid
# of '#', and two module rows fit in one text row.
try {
    $qrRows = & $venvPy (Join-Path $serverDir 'tools\qrterm.py') --raw $pairAddr
    if ($qrRows) {
        if ($qrRows.Count % 2 -ne 0) {
            $qrRows = @($qrRows) + ('0' * $qrRows[0].Length)
        }
        $fullBlock = [char]0x2588
        $upperBlock = [char]0x2580
        $lowerBlock = [char]0x2584
        for ($r = 0; $r -lt $qrRows.Count; $r += 2) {
            $top = $qrRows[$r]
            $bottom = $qrRows[$r + 1]
            $cells = [System.Text.StringBuilder]::new()
            for ($c = 0; $c -lt $top.Length; $c++) {
                $isTop = $top[$c] -eq '1'
                $isBottom = $bottom[$c] -eq '1'
                if ($isTop -and $isBottom) { [void]$cells.Append($fullBlock) }
                elseif ($isTop) { [void]$cells.Append($upperBlock) }
                elseif ($isBottom) { [void]$cells.Append($lowerBlock) }
                else { [void]$cells.Append(' ') }
            }
            Write-Host $cells.ToString() -ForegroundColor Black -BackgroundColor White
        }
    } else {
        Write-Host '  (could not draw the QR here, use the dashboard one)' -ForegroundColor Yellow
    }
} catch {
    Write-Host '  (could not draw the QR here, use the dashboard one)' -ForegroundColor Yellow
}

Write-Host "  Close this window to stop. Phone can't connect? Run KairoPad.bat -Firewall" -ForegroundColor DarkGray

if (-not $NoBrowser) {
    # 127.0.0.1, not localhost: the name resolves to ::1 first, and a filtered
    # IPv6 SYN costs ~140 ms per connection on Windows.
    Start-Process "http://127.0.0.1:$httpPort/" | Out-Null
}

# Live player count. The server keeps logging to a file, so this window is
# never on the input path: if it blocks, the gamepad keeps working.
$lastText = ''
while (-not $proc.HasExited) {
    $count = -1
    try {
        $state = Invoke-RestMethod -Uri "http://127.0.0.1:$httpPort/api/state" -TimeoutSec 2
        $count = @($state.gamepads | Where-Object { $_.connected }).Count
    } catch { }
    $text = if ($count -ge 0) { "  Players: $count/4" } else { '  Players: ?/4  (server not answering)' }
    if ($text -ne $lastText) {
        $lastText = $text
        Write-Host ("`r" + $text.PadRight(50)) -NoNewline
    }
    Start-Sleep -Milliseconds 1000
}

Remove-Item $portFile -ErrorAction SilentlyContinue
