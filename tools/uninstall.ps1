# Removes Habbo Companion. The user's presets and settings in %APPDATA%\Habbo Companion are kept.
param([switch]$Elevated)
Add-Type -AssemblyName System.Windows.Forms
$name = "Habbo Companion"
$dir = Join-Path $env:ProgramFiles $name

if (-not $Elevated) {
    if ([System.Windows.Forms.MessageBox]::Show("Remover o Habbo Companion?", $name, "YesNo", "Question") -ne "Yes") { exit 0 }
    if (Get-Process -Name $name -ErrorAction SilentlyContinue) {
        [System.Windows.Forms.MessageBox]::Show("Feche o Habbo Companion e tente de novo.", $name, "OK", "Warning") | Out-Null
        exit 1
    }
    $id = [Security.Principal.WindowsIdentity]::GetCurrent()
    if (-not (New-Object Security.Principal.WindowsPrincipal $id).IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
        Start-Process powershell -Verb RunAs -ArgumentList @(
            "-NoProfile", "-ExecutionPolicy", "Bypass", "-WindowStyle", "Hidden", "-File", "`"$PSCommandPath`"", "-Elevated")
        exit 0
    }
}
foreach ($lnk in (Join-Path ([Environment]::GetFolderPath("CommonDesktopDirectory")) "$name.lnk"),
                 (Join-Path ([Environment]::GetFolderPath("CommonPrograms")) "$name.lnk")) {
    if (Test-Path $lnk) { Remove-Item $lnk -Force }
}
Remove-Item "HKLM:\Software\Microsoft\Windows\CurrentVersion\Uninstall\HabboCompanion" -Force -ErrorAction SilentlyContinue
# the folder goes last: this script runs from inside it, so a short helper deletes it after this one ends
Start-Process powershell -WindowStyle Hidden -ArgumentList "-NoProfile -Command Start-Sleep 2; Remove-Item -LiteralPath '$dir' -Recurse -Force"
[System.Windows.Forms.MessageBox]::Show("Habbo Companion removido.`nSeus presets continuam em %APPDATA%\Habbo Companion.", $name) | Out-Null
