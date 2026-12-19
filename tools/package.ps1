# Builds the Habbo Companion installer: dist\Instalar-Habbo-Companion.exe
#   1. jpackage makes "Habbo Companion.exe" with G-Earth's Java runtime (it has JavaFX)
#   2. G-Earth's engine (G-Earth.exe, libs) goes next to our jar; our classes come first on the classpath
#   3. IExpress (part of Windows) wraps the zipped app and setup.ps1 into one installer .exe
# Run build.ps1 first (out\classes must exist).
param([string]$GEarth = "$env:USERPROFILE\Downloads\G-Earth-windows-x64", [string]$Version = "1.0.1")
$ErrorActionPreference = "Stop"
$repo = Split-Path $PSScriptRoot -Parent
Set-Location $repo
$JDK = (Get-ChildItem "$env:USERPROFILE\.jdks" -Directory -Filter "jdk-21*" | Select-Object -First 1).FullName
if (-not (Test-Path out\classes\companion\HabboCompanion.class)) { throw "Run build.ps1 first." }

$dist = Join-Path $repo "dist"
if (Test-Path $dist) { Remove-Item $dist -Recurse -Force }
$inDir = New-Item -ItemType Directory "$dist\input"
& "$JDK\bin\jar.exe" --create --file "$inDir\HabboCompanion.jar" -C out\classes .
if ($LASTEXITCODE -ne 0) { throw "jar failed" }

& "$JDK\bin\jpackage.exe" --type app-image --name "Habbo Companion" --app-version $Version `
    --description "Habbo Companion" --vendor "Habbo Companion" `
    --input $inDir --main-jar HabboCompanion.jar --main-class companion.HabboCompanion `
    --runtime-image "$GEarth\jre" --icon "$PSScriptRoot\companion.ico" --dest "$dist\image" `
    --java-options "-Dstdout.encoding=UTF-8" --java-options "-Dstderr.encoding=UTF-8"
if ($LASTEXITCODE -ne 0) { throw "jpackage failed" }

$app = "$dist\image\Habbo Companion"
foreach ($f in "G-Earth.exe", "G-MemZ-x32.exe", "G-MemZ-x64.exe", "messages.json") {
    if (Test-Path "$GEarth\$f") { Copy-Item "$GEarth\$f" "$app\app\" }
}
Copy-Item "$GEarth\libs" "$app\app\libs" -Recurse
Copy-Item "$repo\licenses" "$app\licenses" -Recurse -ErrorAction SilentlyContinue

# classpath: ours first (it replaces two G-Earth classes), then G-Earth and its libraries
$cfg = "$app\app\Habbo Companion.cfg"
$lines = Get-Content $cfg | Where-Object { $_ -notmatch '^app\.classpath=' }
$cp = @('app.classpath=$APPDIR\HabboCompanion.jar', 'app.classpath=$APPDIR\G-Earth.exe') +
      (Get-ChildItem "$app\app\libs" -Filter *.jar | Sort-Object Name | ForEach-Object { 'app.classpath=$APPDIR\libs\' + $_.Name })
$out = foreach ($l in $lines) { $l; if ($l -eq '[Application]') { $cp } }
$out | Set-Content -Encoding ascii $cfg

# the installer: zip + setup script, wrapped by IExpress
$pay = New-Item -ItemType Directory "$dist\payload"
Compress-Archive -Path "$app\*" -DestinationPath "$pay\HabboCompanion.zip" -CompressionLevel Optimal
Copy-Item "$PSScriptRoot\setup.ps1", "$PSScriptRoot\uninstall.ps1" $pay
"@powershell -NoProfile -ExecutionPolicy Bypass -File setup.ps1" | Set-Content -Encoding ascii "$pay\setup.cmd"
$target = "$dist\Instalar-Habbo-Companion.exe"
$files = "HabboCompanion.zip", "setup.ps1", "uninstall.ps1", "setup.cmd"
$sed = @"
[Version]
Class=IEXPRESS
SEDVersion=3
[Options]
PackagePurpose=InstallApp
ShowInstallProgramWindow=0
HideExtractAnimation=0
UseLongFileName=1
InsideCompressed=0
CAB_FixedSize=0
CAB_ResvCodeSigning=0
RebootMode=N
InstallPrompt=%InstallPrompt%
DisplayLicense=%DisplayLicense%
FinishMessage=%FinishMessage%
TargetName=%TargetName%
FriendlyName=%FriendlyName%
AppLaunched=%AppLaunched%
PostInstallCmd=%PostInstallCmd%
AdminQuietInstCmd=%AdminQuietInstCmd%
UserQuietInstCmd=%UserQuietInstCmd%
SourceFiles=SourceFiles
[Strings]
InstallPrompt=
DisplayLicense=
FinishMessage=
TargetName=$target
FriendlyName=Habbo Companion
AppLaunched=setup.cmd
PostInstallCmd=<None>
AdminQuietInstCmd=
UserQuietInstCmd=
$((0..($files.Count - 1) | ForEach-Object { "FILE$_=`"$($files[$_])`"" }) -join "`r`n")
[SourceFiles]
SourceFiles0=$pay\
[SourceFiles0]
$((0..($files.Count - 1) | ForEach-Object { "%FILE$_%=" }) -join "`r`n")
"@
$sed | Set-Content -Encoding ascii "$dist\installer.sed"
& "$env:SystemRoot\System32\iexpress.exe" /N /Q "$dist\installer.sed" | Out-Null
for ($i = 0; $i -lt 600 -and -not (Test-Path $target); $i++) { Start-Sleep -Milliseconds 500 }
if (-not (Test-Path $target)) { throw "IExpress did not make the installer" }
Write-Host "Installer: $target ($([math]::Round((Get-Item $target).Length / 1MB)) MB)"
