param([switch]$Test, [string]$TestFilter = "")
$ErrorActionPreference = "Continue"   # native tools write notes to stderr; we check $LASTEXITCODE instead
Set-Location $PSScriptRoot

$JDK = (Get-ChildItem "$env:USERPROFILE\.jdks" -Directory -Filter "jdk-21*" | Select-Object -First 1).FullName
$GE = "$env:USERPROFILE\Downloads\G-Earth-windows-x64"
$javac = "$JDK\bin\javac.exe"; $jar = "$JDK\bin\jar.exe"; $java = "$JDK\bin\java.exe"
$libs = "$GE\libs\*"
$bundle = @("G-Earth-Api-*", "json-*", "commons-io-*", "richtextfx-*", "reactfx-*", "flowless-*", "undofx-*",
            "wellbehavedfx-*", "slf4j-api-*", "jul-to-slf4j-*", "logback-classic-*", "logback-core-*")

if (Test-Path out) { Remove-Item out -Recurse -Force }
New-Item -ItemType Directory out/classes, out/fat, out/test-classes | Out-Null

# --- compile main (JavaFX comes from G-Earth's bundled JRE image) ---
$srcs = Get-ChildItem src/main/java -Recurse -Filter *.java | ForEach-Object { $_.FullName }
$srcs | Set-Content -Encoding ascii out/sources.txt
& $javac --system "$GE\jre" -encoding UTF-8 -nowarn -cp "$libs;$GE\G-Earth.exe" -d out/classes "@out/sources.txt"
if ($LASTEXITCODE -ne 0) { throw "javac failed" }
# resources: non-java files under src/main/java and src/main/resources
foreach ($root in @("src/main/java", "src/main/resources")) {
    if (Test-Path $root) {
        Get-ChildItem $root -Recurse -File | Where-Object { $_.Extension -ne ".java" } | ForEach-Object {
            $rel = $_.FullName.Substring((Resolve-Path $root).Path.Length + 1)
            $dst = Join-Path out/classes $rel
            New-Item -ItemType Directory -Force (Split-Path $dst) | Out-Null
            Copy-Item $_.FullName $dst
        }
    }
}

# --- fat jar ---
Push-Location out/fat
foreach ($pat in $bundle) {
    Get-ChildItem "$GE\libs" -Filter "$pat.jar" | ForEach-Object { & $jar xf $_.FullName }
}
Remove-Item META-INF -Recurse -Force -ErrorAction SilentlyContinue
Pop-Location
Copy-Item out/classes/* out/fat -Recurse -Force
"Main-Class: gbuild.GBuildLauncher`r`nBuild-Jdk: 21`r`nBuild-Jdk-Spec: 21`r`nImplementation-Title: G-Build`r`nImplementation-Version: 1.0.6`r`n" |
    Set-Content -Encoding ascii out/manifest.txt
& $jar cfm out/GBuild.jar out/manifest.txt -C out/fat .
if ($LASTEXITCODE -ne 0) { throw "jar failed" }
Write-Host "Built out/GBuild.jar"

if ($Test) {
    $junit = "tools\junit-console.jar"
    $tsrcs = Get-ChildItem src/test/java -Recurse -Filter *.java | ForEach-Object { $_.FullName }
    $tsrcs | Set-Content -Encoding ascii out/test-sources.txt
    & $javac --system "$GE\jre" -encoding UTF-8 -nowarn -cp "out/classes;$libs;$GE\G-Earth.exe;$junit" -d out/test-classes "@out/test-sources.txt"
    if ($LASTEXITCODE -ne 0) { throw "test javac failed" }
    if (Test-Path src/test/resources) { Copy-Item src/test/resources/* out/test-classes -Recurse -Force }
    $sel = if ($TestFilter) { @("--select-class", $TestFilter) } else { @("--scan-class-path", "out/test-classes") }
    $libList = (Get-ChildItem "$GE\libs" -Filter *.jar | ForEach-Object { $_.FullName }) -join ";"
    & "$GE\jre\bin\java.exe" -jar $junit execute --class-path "out/test-classes;out/classes;$GE\G-Earth.exe;$libList" @sel --details=tree --disable-banner --disable-ansi-colors
    if ($LASTEXITCODE -ne 0) { throw "tests failed" }
}
