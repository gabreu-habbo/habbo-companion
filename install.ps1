param([string]$GEarth = "$env:USERPROFILE\Downloads\G-Earth-windows-x64")
$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot
$dst = Join-Path $GEarth "Extensions\G-Build_1.0.0"
New-Item -ItemType Directory -Force (Join-Path $dst "extension") | Out-Null
'["java","-jar","GBuild.jar","-c","{cookie}","-p","{port}","-f","{filename}"]' |
    Set-Content -Encoding ascii -NoNewline (Join-Path $dst "command.txt")
Copy-Item out\GBuild.jar (Join-Path $dst "extension\GBuild.jar") -Force
Write-Host "Installed to $dst"
