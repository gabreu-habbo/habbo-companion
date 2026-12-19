# Habbo Companion setup (runs from the installer).
# The app runs as administrator (it edits the hosts file), so it is installed where only administrators can write:
# Program Files. What the user makes (presets, looks, log, cache) lives in %APPDATA%\Habbo Companion.
param([switch]$Elevated)
$ErrorActionPreference = "Stop"
Add-Type -AssemblyName System.Windows.Forms
$name = "Habbo Companion"
$dir = Join-Path $env:ProgramFiles $name
$exe = Join-Path $dir "$name.exe"

function Say([string]$text, [string]$buttons = "OK", [string]$icon = "Information") {
    [System.Windows.Forms.MessageBox]::Show($text, $name, $buttons, $icon)
}

function Test-Admin {
    $id = [Security.Principal.WindowsIdentity]::GetCurrent()
    (New-Object Security.Principal.WindowsPrincipal $id).IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)
}

try {
    if (-not $Elevated) {
        while (Get-Process -Name $name -ErrorAction SilentlyContinue) {
            if ((Say "Feche o Habbo Companion para continuar a instalação." "OKCancel" "Warning") -ne "OK") { exit 1 }
        }
        # an older test copy installed for this user only: keep its presets, then remove it
        $old = Join-Path $env:LOCALAPPDATA "Programs\$name"
        if (Test-Path $old) {
            $presets = Join-Path $old "app\presets"
            if (Test-Path $presets) {
                $keep = Join-Path $env:APPDATA "$name\presets"
                New-Item -ItemType Directory -Force $keep | Out-Null
                Copy-Item "$presets\*" $keep -Recurse -Force
            }
            foreach ($lnk in (Join-Path ([Environment]::GetFolderPath("Desktop")) "$name.lnk"),
                             (Join-Path ([Environment]::GetFolderPath("Programs")) "$name.lnk")) {
                if (Test-Path $lnk) { Remove-Item $lnk -Force }
            }
            Remove-Item "HKCU:\Software\Microsoft\Windows\CurrentVersion\Uninstall\HabboCompanion" -Force -ErrorAction SilentlyContinue
            Remove-Item $old -Recurse -Force -ErrorAction SilentlyContinue
        }
        if (-not (Test-Admin)) {
            # the copy to Program Files needs administrator: Windows asks once; wait, as the installer's files go when this ends.
            # WaitForExit, not -Wait: -Wait also waits for what that process opens, and it opens the app at the end.
            $p = Start-Process powershell -Verb RunAs -PassThru -ArgumentList @(
                "-NoProfile", "-ExecutionPolicy", "Bypass", "-WindowStyle", "Hidden", "-File", "`"$PSCommandPath`"", "-Elevated")
            $null = $p.Handle          # keeps the exit code readable after it ends
            $p.WaitForExit()
            exit $p.ExitCode
        }
    }

    New-Item -ItemType Directory -Force $dir | Out-Null
    foreach ($part in "runtime", "app", "licenses") { if (Test-Path "$dir\$part") { Remove-Item "$dir\$part" -Recurse -Force } }
    Expand-Archive -Path (Join-Path $PSScriptRoot "HabboCompanion.zip") -DestinationPath $dir -Force
    Copy-Item (Join-Path $PSScriptRoot "uninstall.ps1") $dir -Force

    $shell = New-Object -ComObject WScript.Shell
    foreach ($folder in [Environment]::GetFolderPath("CommonDesktopDirectory"), [Environment]::GetFolderPath("CommonPrograms")) {
        $lnk = $shell.CreateShortcut((Join-Path $folder "$name.lnk"))
        $lnk.TargetPath = $exe
        $lnk.WorkingDirectory = $dir
        $lnk.IconLocation = "$exe,0"
        $lnk.Description = "Ferramentas de construção e de personagem para o Habbo"
        $lnk.Save()
    }

    # "Aplicativos instalados" in Windows settings can remove it
    $key = "HKLM:\Software\Microsoft\Windows\CurrentVersion\Uninstall\HabboCompanion"
    New-Item -Force $key | Out-Null
    $size = [int]((Get-ChildItem $dir -Recurse -File | Measure-Object Length -Sum).Sum / 1KB)
    $values = @{
        DisplayName = $name; DisplayIcon = "$exe,0"; DisplayVersion = "1.0.1"; Publisher = $name
        InstallLocation = $dir; EstimatedSize = $size; NoModify = 1; NoRepair = 1
        UninstallString = "powershell -NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File `"$dir\uninstall.ps1`""
    }
    foreach ($k in $values.Keys) {
        $type = if ($values[$k] -is [int]) { "DWord" } else { "String" }
        New-ItemProperty -Path $key -Name $k -Value $values[$k] -PropertyType $type -Force | Out-Null
    }

    $open = Say "Habbo Companion instalado.`n`nO atalho está na Área de Trabalho e no Menu Iniciar. Ao abrir, o Windows pede permissão de administrador: é para o app se conectar ao Habbo.`n`nAbrir agora?" "YesNo"
    if ($open -eq "Yes") { Start-Process $exe }
} catch {
    Say "Não deu para instalar: $($_.Exception.Message)" "OK" "Error" | Out-Null
    exit 1
}
