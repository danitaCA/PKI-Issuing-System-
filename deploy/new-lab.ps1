# Evaluate in a fresh PowerShell process. No production secrets.
$ErrorActionPreference='Stop'
$env:PKI_FILES=(New-Item -ItemType Directory -Path (Join-Path $env:TEMP ("ca-lab-"+[guid]::NewGuid().ToString('N')))).FullName
foreach($name in 'admin','db_password','db_root','pin','jwt','scrape_token','grafana_password'){
    $value=[guid]::NewGuid().ToString('N')+[guid]::NewGuid().ToString('N')+'Aa1!'
    [IO.File]::WriteAllText((Join-Path $env:PKI_FILES $name),$value)
}
$openssl='C:/Program Files/Git/usr/bin/openssl.exe'
$oldConfig=$env:OPENSSL_CONF
$env:OPENSSL_CONF=Join-Path $env:PKI_FILES 'lab.cnf'
[IO.File]::WriteAllText($env:OPENSSL_CONF,"[req]`ndistinguished_name=dn`n[dn]`n")
Push-Location $env:PKI_FILES
try {
    & $openssl req -quiet -x509 -newkey rsa:3072 -nodes -days 1 -subj '/CN=issuer.example.org' -addext 'subjectAltName=DNS:issuer.example.org' -keyout tls.key -out tls.crt
    if($LASTEXITCODE){throw 'TLS certificate generation failed'}
    & $openssl req -quiet -x509 -newkey rsa:3072 -nodes -days 1 -subj '/CN=Disposable Operator' -addext 'basicConstraints=critical,CA:TRUE' -keyout operator.key -out operator.crt
    if($LASTEXITCODE){throw 'Operator certificate generation failed'}
} finally { Pop-Location; $env:OPENSSL_CONF=$oldConfig }
Write-Output "Disposable lab directory $env:PKI_FILES"
