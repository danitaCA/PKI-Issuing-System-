$ErrorActionPreference='Continue'
$build=(Resolve-Path backend/target).Path
git ls-files --cached --others --exclude-standard |Set-Content -Encoding ASCII "$build/source-list.txt"
tar.exe -cf "$build/source8.tar" -T "$build/source-list.txt"
if($LASTEXITCODE){throw 'Source snapshot failed'}
docker run --rm --network none --cap-drop ALL --memory 384m --cpus 1 -v "${build}/source8.tar:/source.tar:ro" --entrypoint sh aquasec/trivy:0.69.3 -c 'mkdir /src && cd /src && tar -xf /source.tar && trivy fs --scanners secret --exit-code 1 --format json .' > "$build/source8.json"
$scanExit=$LASTEXITCODE
$report=Get-Content "$build/source8.json" -Raw -ErrorAction Stop|ConvertFrom-Json -ErrorAction Stop
if($report.SchemaVersion -ne 2){throw 'Invalid Trivy report'}
$findings=@($report.Results | ForEach-Object { $_.Secrets } | Where-Object { $null -ne $_ })
if($findings.Count -gt 0){throw 'Review findings in local Trivy output'}
if($scanExit -ne 0){throw 'Trivy secret scan failed'}
Write-Output 'Scan finished'
