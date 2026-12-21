$ErrorActionPreference='Stop'
$dir=Join-Path $PSScriptRoot '../backend/target/apks'
New-Item -Type Directory -Force $dir|Out-Null
$base='https://dl-cdn.alpinelinux.org/alpine/v3.24/main/x86_64'
foreach($name in 'softhsm-2.7.0-r0','libgcc-15.2.0-r5','libstdc++-15.2.0-r5','sqlite-3.54.1-r1','libncursesw-6.6_p20260516-r0','ncurses-terminfo-base-6.6_p20260516-r0','readline-8.3.3-r1'){
    curl.exe --max-time 120 --retry 2 -fsSL -o "$dir/$name.apk" "$base/$name.apk"
    if($LASTEXITCODE){throw "Failed to download $name"}
}
