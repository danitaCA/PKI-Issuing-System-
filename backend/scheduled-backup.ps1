# Run from a dedicated scheduled task after the external maintenance controller has fenced writers.
[CmdletBinding()]
param([ValidateRange(1,168)][int]$IntervalHours=24)
$ErrorActionPreference='Stop'
if (!$env:PKI_RECOVERY_ROOT -or !$env:PKI_BACKUP_SCHEMA) {throw 'Missing recovery configuration.'}
$root=(Get-Item -LiteralPath $env:PKI_RECOVERY_ROOT).FullName
$utc=[DateTime]::UtcNow
$recent=Get-ChildItem -LiteralPath $root -Directory -Filter 'set-*' |
    Where-Object { $_.CreationTimeUtc -gt $utc.AddHours(-$IntervalHours) -and (Test-Path -LiteralPath (Join-Path $_.FullName 'completed')) }
if ($recent) { return }
if ($env:PKI_FENCED_WINDOW_UTC -ne $utc.ToString('yyyyMMddHH')) { throw 'No approved fenced maintenance window for this UTC hour.' }
$vault=Join-Path $root ('set-'+$utc.ToString('yyyyMMddHHmmss'))
& (Join-Path $PSScriptRoot 'recovery.ps1') -Operation backup -Schema $env:PKI_BACKUP_SCHEMA -Vault $vault -Store (Join-Path $root 'token') -DataKey (Join-Path $root 'data.key') -TokenKey (Join-Path $root 'token.key') -WritersFenced
New-Item -ItemType File -Path (Join-Path $vault 'completed') | Out-Null
