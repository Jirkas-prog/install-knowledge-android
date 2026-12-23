param([string]$JavaHome = $env:JAVA_HOME, [string]$AndroidHome = $env:ANDROID_HOME)
$ErrorActionPreference = 'Stop'
if (-not $JavaHome) { $JavaHome = 'C:\Program Files (x86)\Android\openjdk\jdk-17.0.8.101-hotspot' }
if (-not $AndroidHome) { $AndroidHome = 'C:\Program Files (x86)\Android\android-sdk' }
$android = Split-Path $PSScriptRoot -Parent
$json = Join-Path $PSScriptRoot 'json-20250517.jar'
if ((Get-FileHash -LiteralPath $json -Algorithm SHA256).Hash -ne '3EA61B2A06E31EDF1C91134FE9106B0EBB16628BE169F3DB75BC7A2B06B45796') {
    throw 'Run android/tools/deps.ps1 -Tests to install the test dependencies.'
}
$out = Join-Path $android 'build\analytics-tests'
New-Item -ItemType Directory -Force -Path $out | Out-Null
$cp = "$json;$AndroidHome\platforms\android-34\android.jar;$out"
& "$JavaHome\bin\javac.exe" -encoding UTF-8 -cp $cp -d $out "$android\src\cz\jirkas\installknowledge\Analytics.java" "$android\src\cz\jirkas\installknowledge\Feed.java" "$PSScriptRoot\AnalyticsEraseTest.java"
if ($LASTEXITCODE) { throw 'Analytics test compilation failed' }
& "$JavaHome\bin\java.exe" -cp $cp cz.jirkas.installknowledge.AnalyticsEraseTest
if ($LASTEXITCODE) { throw 'Analytics tests failed' }
