param([ValidateRange(0,120)][int]$SustainSeconds=0)
$ErrorActionPreference='Stop'
$env:PKI_BENCH_SECONDS="$SustainSeconds"
$work=New-Item -ItemType Directory -Path (Join-Path $env:TEMP ("pki8-"+[guid]::NewGuid().ToString("N")))
$store=New-Item -ItemType Directory -Path (Join-Path $work.FullName 'token')
$util='C:/SoftHSM2/bin/softhsm2-util.exe'
$env:SOFTHSM2_CONF=Join-Path $work.FullName 'token.conf'
$env:SOFTHSM2_SLOT_INDEX='0'
$env:SOFTHSM2_PIN=[guid]::NewGuid().ToString('N')
$env:JAVA_TOOL_OPTIONS='-Xmx384m -XX:+UseSerialGC -XX:ActiveProcessorCount=4'
try {
    @(("directories.tokendir = "+$store.FullName.Replace('\','/')),"objectstore.backend = file","log.level = ERROR") | Set-Content -Encoding ASCII $env:SOFTHSM2_CONF
    $slots=& $util --show-slots
    if ($LASTEXITCODE -or ($slots -match 'Initialized:\s+yes') -or !($slots -match 'Initialized:\s+no')) {throw 'Expected empty test token directory'}
    & $util --init-token --free --label LocalWorkload --so-pin ([guid]::NewGuid().ToString('N')) --pin $env:SOFTHSM2_PIN
    if ($LASTEXITCODE) { throw 'Disposable token initialization failed' }
    & "$PSScriptRoot/verify-mysql.ps1" -Tests LocalWorkload
    (Select-String -Path "$PSScriptRoot/target/mysql-verification.log" -Pattern '^(ENV |BENCH |HSM |GC8 |PLAN |POOL |PAGE )').Line
} finally {
    $env:SOFTHSM2_PIN=$null
    $env:SOFTHSM2_CONF=$null
    $env:SOFTHSM2_SLOT_INDEX=$null
    $env:JAVA_TOOL_OPTIONS=$null
    $env:PKI_BENCH_SECONDS=$null
    Write-Output "Disposable token directory: $work"
}
