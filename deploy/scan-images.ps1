$build=(Resolve-Path backend/target).Path
$findings=0
foreach($name in 'proxy','app'){
    docker save "pki8verify-${name}:latest" --output "$build/$name.tar"
    if($LASTEXITCODE){throw 'Image export failed'}
    docker run --rm --memory 512m --cpus 1 --network none --cap-drop ALL -v "${build}/${name}.tar:/image.tar:ro" --entrypoint sh aquasec/trivy:0.69.3 -c 'cp /image.tar /tmp/scan.tar && trivy image --no-progress --offline-scan --timeout 12m --scanners secret --input /tmp/scan.tar --format json' > "$build/$name-secrets.json"
    if($LASTEXITCODE){throw 'Image secret scan failed'}
    $matches8=(Get-Content "$build/$name-secrets.json" -Raw|ConvertFrom-Json).Results|ForEach-Object {$_.Secrets}|Where-Object {$_}
    $findings+=@($matches8).Count
    "$name secret alerts: $(@($matches8).Count)"
}
if($findings){throw 'Review local image findings'}
