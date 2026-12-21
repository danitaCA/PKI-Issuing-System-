$ErrorActionPreference='Continue'
$build=(Resolve-Path backend/target).Path
git ls-files --cached --others --exclude-standard |Set-Content -Encoding ASCII "$build/source-list.txt"
tar.exe -cf "$build/source8.tar" -T "$build/source-list.txt"
if($LASTEXITCODE){throw 'Source snapshot failed'}
docker run --rm --network none --cap-drop ALL --memory 384m --cpus 1 -v "${build}/source8.tar:/source.tar:ro" --entrypoint sh aquasec/trivy:0.69.3 -c 'mkdir /src && cd /src && tar -xf /source.tar && trivy fs --scanners secret --format json .' > "$build/source8.json"
if($LASTEXITCODE){throw 'Trivy secret scan failed'}
(Get-Content "$build/source8.json" -Raw|ConvertFrom-Json).Results|ForEach-Object {$_.Target;$_.Secrets.RuleID}
$report=Get-Content "$build/source8.json" -Raw|ConvertFrom-Json
if($report.Results.Secrets){throw 'Review findings in local Trivy output'}
Write-Output 'Scan finished'
