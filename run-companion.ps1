# Development run of Habbo Companion (needs administrator: the engine edits the hosts file, like G-Earth).
$GE = "$env:USERPROFILE\Downloads\G-Earth-windows-x64"
$repo = $PSScriptRoot
$ErrorActionPreference = "Continue"
Set-Location $GE
# our classes first: they replace two G-Earth classes (packet hand-off and engine warnings)
& "$GE\jre\bin\java.exe" "-Dstdout.encoding=UTF-8" "-Dstderr.encoding=UTF-8" "-Dgbuild.presets=$GE\Extensions\G-Build_1.0.0\extension\presets" -cp "$repo\out\classes;$GE\G-Earth.exe;$GE\libs\*" companion.HabboCompanion 2>&1 |
    ForEach-Object { "$_" } | Out-File -Encoding utf8 "$repo\out\companion.log"
