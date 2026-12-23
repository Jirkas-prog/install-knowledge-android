param([switch]$Tests)
$ErrorActionPreference = 'Stop'
# Fixed Maven coordinates with SHA-256. Only the four runtime jars go into the APK.
$items = @(
    @('com/android/tools/r8/9.6.3/r8-9.6.3.jar', '1B6A1AE2E088C7821256C71E1E5DF7B0D0B1E4ED397BEDE779BFE116754895AC'),
    @('eu/agno3/jcifs/jcifs-ng/2.1.10/jcifs-ng-2.1.10.jar', '1940332A416644B3B464335D0E0FB12530FB2C1E4CFB57E7D3339B46B2F0AF48'),
    @('org/bouncycastle/bcprov-jdk18on/1.83/bcprov-jdk18on-1.83.jar', '82CF3A2AF766C3BC874F6D36B9F20A8B99A8F09762DC776E8A227A45D8DAAAFB'),
    @('org/slf4j/slf4j-api/1.7.36/slf4j-api-1.7.36.jar', 'D3EF575E3E4979678DC01BF1DCCE51021493B4D11FB7F1BE8AD982877C16A1C0'), # gitleaks:allow SHA-256 of the public SLF4J jar
    @('org/slf4j/slf4j-nop/1.7.36/slf4j-nop-1.7.36.jar', 'C214958B07816CB4412B30C7BDBD4308FFDC6BA2A83767B8F3A9229CBD9274D6')
)
if ($Tests) {
    $items += ,@('org/json/json/20250517/json-20250517.jar', '3EA61B2A06E31EDF1C91134FE9106B0EBB16628BE169F3DB75BC7A2B06B45796')
}
$lib = Join-Path (Split-Path $PSScriptRoot -Parent) 'lib'
New-Item -ItemType Directory -Force -Path $lib | Out-Null
foreach ($item in $items) {
    $coord, $digest = $item
    $buildTool = $coord.StartsWith('com/android/tools/')
    $mirror = if ($buildTool) { 'https://dl.google.com/dl/android/maven2' } else { 'https://repo.maven.apache.org/maven2' }
    $folder = if ($buildTool -or $coord.StartsWith('org/json/')) { $PSScriptRoot } else { $lib }
    $target = Join-Path $folder ([IO.Path]::GetFileName($coord))
    if (-not (Test-Path -LiteralPath $target -PathType Leaf)) {
        $tmp = "$target.download"
        Invoke-WebRequest -UseBasicParsing -Uri "$mirror/$coord" -OutFile $tmp -MaximumRedirection 0 -TimeoutSec 120
        if ((Get-FileHash -LiteralPath $tmp -Algorithm SHA256).Hash -ne $digest) { throw "Invalid SHA-256: $coord" }
        Move-Item -LiteralPath $tmp -Destination $target
    }
    if ((Get-FileHash -LiteralPath $target -Algorithm SHA256).Hash -ne $digest) { throw "Invalid SHA-256: $coord" }
}
