$components=(Get-Content backend/target/bom.json -Raw|ConvertFrom-Json).components
$queries=@($components|Where-Object {$_.group -and $_.group -notmatch '^com.pki'}|ForEach-Object {@{package=@{ecosystem='Maven';name="$($_.group):$($_.name)"};version=$_.version}})
[IO.File]::WriteAllText((Join-Path $pwd 'backend/target/osv-input.json'),(@{queries=$queries}|ConvertTo-Json -Depth 6))
curl.exe -fsS --max-time 60 --retry 1 -H "Content-Type: application/json" --data-binary "@backend/target/osv-input.json" https://api.osv.dev/v1/querybatch -o backend/target/osv-response.json
if($LASTEXITCODE){exit 1}
$rows=(Get-Content backend/target/osv-response.json -Raw|ConvertFrom-Json).results
if($rows.Count -ne $queries.Count){throw 'Incomplete response'}
for($i=0;$i -lt $rows.Count;$i++){if($rows[$i].vulns){"$($queries[$i].package.name) $($rows[$i].vulns.id -join ',')"}}
