param([string]$Bin = 'C:\Program Files\MySQL\MySQL Server 8.0\bin',
      [string]$Tests = '*Test', [int]$Port = 33951, [switch]$CompactDatabase)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$work = Join-Path $env:TEMP ("pki51-" + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $work | Out-Null
$data = Join-Path $work 'data'
$init = Join-Path $work 'start.sql'
$env:PKI_MYSQL_BIN = $Bin
$env:PKI_MYSQL_USER = 'pki_test'
$env:PKI_RECOVERY_USER = 'pki_recovery'
$env:PKI_RECOVERY_PASSWORD = [guid]::NewGuid().ToString('N') + 'Aa1!'
$env:PKI_MYSQL_PORT = "$Port"
$env:PKI_MYSQL_PASSWORD = [guid]::NewGuid().ToString('N') + 'Aa1!'
$rootPassword = [guid]::NewGuid().ToString('N') + 'Aa1!'
$server = Join-Path $Bin 'mysqld.exe'
$admin = Join-Path $Bin 'mysqladmin.exe'
$env:MYSQL_PWD = $rootPassword
$client = @('--no-defaults','--protocol=tcp','--host=127.0.0.1',"--port=$Port",'--user=pki_control')
try {
    & $server --no-defaults --initialize-insecure --innodb-flush-log-at-trx-commit=2 "--datadir=$data" --innodb-buffer-pool-size=64M --skip-log-bin
    if ($LASTEXITCODE) { throw "Initialization failed in $work" }
    @"
ALTER USER 'root'@'localhost' IDENTIFIED BY '$rootPassword';
CREATE USER 'pki_control'@'127.0.0.1' IDENTIFIED BY '$rootPassword';
GRANT SHUTDOWN,PROCESS ON *.* TO 'pki_control'@'127.0.0.1';
CREATE USER 'pki_test'@'127.0.0.1' IDENTIFIED BY '$env:PKI_MYSQL_PASSWORD';
CREATE DATABASE pki_clean;
CREATE DATABASE pki_upgrade;
CREATE DATABASE pki_live;
CREATE USER 'pki_recovery'@'127.0.0.1' IDENTIFIED BY '$env:PKI_RECOVERY_PASSWORD';
CREATE DATABASE pki_roll;
GRANT ALL ON pki_roll.* TO 'pki_recovery'@'127.0.0.1';
GRANT ALL ON pki_restore.* TO 'pki_recovery'@'127.0.0.1';
CREATE DATABASE pki_restore;
GRANT ALL ON pki_roll.* TO 'pki_test'@'127.0.0.1';
GRANT ALL ON pki_restore.* TO 'pki_test'@'127.0.0.1';
GRANT ALL ON pki_live.* TO 'pki_test'@'127.0.0.1';
CREATE DATABASE pki_workflow;
GRANT ALL ON pki_clean.* TO 'pki_test'@'127.0.0.1';
GRANT ALL ON pki_upgrade.* TO 'pki_test'@'127.0.0.1';
GRANT ALL ON pki_workflow.* TO 'pki_test'@'127.0.0.1';
"@ | Set-Content -LiteralPath $init -Encoding ASCII
    $argsList = @('--no-defaults','--standalone','--bind-address=127.0.0.1','--mysqlx=OFF',
        "--port=$Port",'--skip-log-bin','--innodb-buffer-pool-size=64M','--skip-name-resolve',
        "--datadir=`"$data`"","--init-file=`"$init`"")
    if($CompactDatabase){$argsList+=@('--performance-schema=OFF','--max-connections=48')}
    $process = Start-Process -FilePath $server -ArgumentList $argsList -WindowStyle Hidden -PassThru
    for ($i=0; $i -lt 120; $i++) {
        if ($process.HasExited) { throw "Server failed to start. Inspect $data" }
        if (Test-Path -LiteralPath "$data\pki_workflow") { break }
        Start-Sleep -Seconds 1
    }
    & $admin @client status
    if ($LASTEXITCODE) { throw "Disposable instance unavailable" }
    Remove-Item -LiteralPath $init
    $env:MYSQL_PWD = $null
    New-Item -ItemType Directory -Force -Path (Join-Path $PSScriptRoot 'target') | Out-Null
    & mvn.cmd '-Djacoco.skip=true' "-Dtest=$Tests" package -l target/mysql-verification.log
    if ($LASTEXITCODE) { throw 'Verification failed. See target/mysql-verification.log' }
} finally {
    if ($process -and !$process.HasExited) {
        $env:MYSQL_PWD = $rootPassword
        & $admin @client shutdown
        if (!$process.WaitForExit(30000)) {
            $child = Get-CimInstance Win32_Process -Filter "Name='mysqld.exe'" | Where-Object { $_.CommandLine.Contains($data) }
            foreach ($worker in $child) { Stop-Process -Id $worker.ProcessId -ErrorAction SilentlyContinue }
        }
    }
    $env:MYSQL_PWD = $null
    $env:PKI_MYSQL_PASSWORD = $null
    $env:PKI_RECOVERY_PASSWORD = $null
    $env:PKI_MYSQL_PORT = $null
    if (Test-Path -LiteralPath $init) { Remove-Item -LiteralPath $init }
    Write-Output "Disposable test data directory: $work"
}
