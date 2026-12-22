$ErrorActionPreference='Stop'
$client=if($env:OS -eq 'Windows_NT'){'curl.exe'}else{'curl'}
$hashes=@{}
foreach($line in Get-Content "$PSScriptRoot/updates.sha256"){
    $hash,$package=$line -split '  ',2
    $hashes[$package]=$hash
}
foreach($image in 'app','proxy'){
    $dir=Join-Path $PSScriptRoot "../backend/target/updates-$image"
    New-Item -ItemType Directory -Force $dir | Out-Null
    $files=Get-Content "$PSScriptRoot/$image-patches.txt"
    if(Get-ChildItem $dir -File | Where-Object { $_.Name -notin $files }){ throw 'Unexpected package in update directory' }
    foreach($file in $files){
        if($file -notmatch '^[a-z0-9._+-]+\.apk$'){throw 'Invalid APK name'}
        $dest=Join-Path $dir $file
        & $client --retry 2 --max-time 300 -fsS "https://dl-cdn.alpinelinux.org/alpine/v3.24/main/x86_64/$file" -o $dest
        if($LASTEXITCODE -or (Get-FileHash -Algorithm SHA256 $dest).Hash -ne $hashes[$file]){throw "Missing or mismatched $file"}
    }
}
