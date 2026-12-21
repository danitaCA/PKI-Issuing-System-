# Lightweight working-tree checks. Never print matched credential values.
$ErrorActionPreference='Stop'
$files=git ls-files --cached --others --exclude-standard
if($LASTEXITCODE -or !$files){throw 'Missing repository inventory'}
$count=0
foreach($file in $files){
    if(!(Test-Path -LiteralPath $file -PathType Leaf)){continue}
    $count++
    if($file -match '\.(pem|pfx|p12|key|seal|jks|dump|ibd|bak|object|kdbx|hprof)$|(^|/)\.env$|(^|/)(token-store|backups|audit-checkpoints)/'){
        throw "Unexpected sensitive path $file"
    }
    $content=[IO.File]::ReadAllText((Resolve-Path -LiteralPath $file))
    if($content -match '-----BEGIN (RSA |EC |ENCRYPTED |OPENSSH )?PRIVATE KEY-----[\r\n]+[A-Za-z0-9+/]{40}|gh[pousr]_[a-zA-Z0-9]{36}|AKIA[A-Z0-9]{16}|jdbc:mysql://[^/\s]+:[^/\s]+@'){
        throw "Review potential secret in $file"
    }
    if($file -match '(^deploy/|application-prod.*yml$|^\.github/)' -and
        $content -match '(?im)^\s*(DB_PASSWORD|JWT_SECRET|SOFTHSM2_PIN|PKI_SCRAPE_TOKEN|PKI_MYSQL_PASSWORD|MYSQL_ROOT_PASSWORD|PKI_BACKUP_KEY|PKI_AUDIT_KEY)\s*[:=]\s*[a-zA-Z0-9]{6}'){
        throw "Review credential assignment in $file"
    }
}
Write-Output "Scanned $count tracked and unignored working-tree files"
