param([string]$JavaHome = $env:JAVA_HOME)
$ErrorActionPreference = 'Stop'
if (-not $JavaHome) { $JavaHome = 'C:\Program Files (x86)\Android\openjdk\jdk-17.0.8.101-hotspot' }
& (Join-Path $PSScriptRoot 'deps.ps1') -Tests
$android = Split-Path $PSScriptRoot -Parent
$out = Join-Path $android 'build\source-tests'
New-Item -ItemType Directory -Force -Path $out | Out-Null
$cp = "$android\lib\*;$PSScriptRoot\json-20250517.jar;$out"
& "$JavaHome\bin\javac.exe" -encoding UTF-8 -cp $cp -d $out "$android\src\cz\jirkas\installknowledge\FeedSource.java" "$android\src\cz\jirkas\installknowledge\Feed.java" "$android\src\cz\jirkas\installknowledge\ScramClient.java" "$PSScriptRoot\LoginInterop.java" "$PSScriptRoot\LoginTest.java" "$PSScriptRoot\FeedSourceTest.java"
if ($LASTEXITCODE) { throw 'Test compilation failed' }
# Self-signed test server identity with deliberately unrelated CN. Never used by the app.
$key = Join-Path $out ("fixture-" + [Guid]::NewGuid().ToString('N') + '.p12')
try {
    & "$JavaHome\bin\keytool.exe" -genkeypair -alias fixture -storetype PKCS12 -keystore $key -storepass test-only -dname CN=fixture.invalid -keyalg EC -validity 1
    if ($LASTEXITCODE) { throw 'Test fixture creation failed' }
    & "$JavaHome\bin\java.exe" -cp $cp cz.jirkas.installknowledge.FeedSourceTest $key (Join-Path (Split-Path $android -Parent) 'content\feed.json')
    if ($LASTEXITCODE) { throw 'Source tests failed' }
} finally {
    if (Test-Path -LiteralPath $key -PathType Leaf) { Remove-Item -LiteralPath $key }
}
