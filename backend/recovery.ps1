# Windows development only. Run under a dedicated custodian account on an isolated host.
[CmdletBinding()]
param(
    [Parameter(Mandatory)][ValidateSet('backup','restore','release')][string]$Operation,
    [Parameter(Mandatory)][ValidatePattern('^[A-Za-z][A-Za-z0-9_]{1,62}$')][string]$Schema,
    [Parameter(Mandatory)][string]$Vault,
    [Parameter(Mandatory)][string]$Store,
    [string]$DataKey,
    [string]$TokenKey,
    [string]$Checkpoint,
    [string]$RootFingerprint,
    [switch]$WritersFenced,
    [switch]$IndependentApproval
)
$ErrorActionPreference='Stop'
if (!$WritersFenced) { throw 'Stop application nodes, scheduled tasks and all other writers first.' }
if ($Operation -ne 'backup' -and (!$IndependentApproval -or $Checkpoint -cnotmatch '^[a-f0-9-]{36}/[a-f0-9]{64}$')) {
    throw 'Require a separately authorized, current incident checkpoint.'
}
if (!$env:PKI_MYSQL_USER -or !$env:PKI_MYSQL_PASSWORD -or !$env:PKI_MYSQL_PORT -or !$env:PKI_MYSQL_BIN) {
    throw 'Provision the dedicated loopback MySQL credentials and binary directory.'
}
$jar=Join-Path $PSScriptRoot 'target\pki-issuing-ca-1.0.0-SNAPSHOT.jar'
if (!(Test-Path -LiteralPath $jar -PathType Leaf)) { throw 'Package the reviewed application first.' }
if ($Operation -eq 'backup') {
    if (Test-Path -LiteralPath $Vault) { throw 'Use a new immutable backup directory.' }
    $folder=New-Item -ItemType Directory -Path $Vault
    $acl=Get-Acl -LiteralPath $folder.FullName
    $acl.SetAccessRuleProtection($true,$false)
    $sid=[Security.Principal.WindowsIdentity]::GetCurrent().User
    $acl.AddAccessRule([Security.AccessControl.FileSystemAccessRule]::new($sid,'FullControl','ContainerInherit,ObjectInherit','None','Allow'))
    Set-Acl -LiteralPath $folder.FullName -AclObject $acl
}
$values=@($Operation,$Schema,$Vault,$Store)
if ($Operation -eq 'release') {
    if (!$env:SOFTHSM2_CONF -or !$env:RECOVERY_PIN -or !$env:RECOVERY_LIBRARY -or $null -eq $env:RECOVERY_SLOT -or $RootFingerprint -notmatch '^[a-f0-9]{64}$') {
        throw 'Provision isolated PKCS#11 configuration, PIN, slot and authenticated root fingerprint.'
    }
    $values+=@($Checkpoint,$RootFingerprint)
} else {
    if (!$DataKey -or !$TokenKey) { throw 'Two independent key file references are required.' }
    $values+=@($DataKey,$TokenKey)
    if ($Operation -eq 'restore') { $values+=$Checkpoint }
}
& java.exe '-Dloader.main=com.pki.ca.service.RecoveryVault' -cp $jar org.springframework.boot.loader.launch.PropertiesLauncher @values
if ($LASTEXITCODE) { throw 'Recovery command failed. Keep the target isolated and investigate.' }
