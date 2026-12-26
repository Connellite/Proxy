param(
    [string]$Phosphur = "$env:TEMP/phosphur-100-proxy-review.zip",
    [string]$Scramjet = "$env:TEMP/proxy-sj-210-inspect.tgz"
)
$ErrorActionPreference = 'Stop'
Push-Location -LiteralPath $PSScriptRoot
try {
    $out='../main/resources/webproxy'
    $versions=ConvertFrom-StringData (Get-Content "$out/versions.properties" -Raw)
    $sj=$versions.scramjet
    $pkgs=@{
        controller='@mercuryworkshop/scramjet-controller'
        libcurl='@mercuryworkshop/libcurl-transport'
        wisp='@mercuryworkshop/wisp-js'
        tls='@reclaimprotocol/tls'
    }
    foreach ($component in $pkgs.Keys) {
        $package=Get-Content "node_modules/$($pkgs[$component])/package.json" -Raw | ConvertFrom-Json
        if ($package.version -ne $versions[$component]) {throw "Unexpected version of $component"}
    }
    if ($versions.phosphur -ne '1.0.0') {throw 'Review the Phosphur shell adapter for this version'}
    function Get-VerifiedArchive($path, $url, $hash) {
        if (!(Test-Path -LiteralPath $path)) { Invoke-WebRequest $url -OutFile $path }
        if ((Get-FileHash -LiteralPath $path).Hash -ne $hash) { throw "Unexpected checksum for $path" }
    }
    Get-VerifiedArchive $Phosphur 'https://github.com/etcherfx/phosphur/releases/download/v1.0.0/phosphur-1.0.0.zip' '338CADEBDD240B5E79A168017EFF4C10FFD50C398D5C0066F46B683026DDB9CA'
    Get-VerifiedArchive $Scramjet "https://github.com/MercuryWorkshop/scramjet/releases/download/v$sj/mercuryworkshop-scramjet-$sj.tgz" $versions.scramjetArchiveSha256
    New-Item -ItemType Directory -Force target | Out-Null
    tar -xf $Phosphur -C target phosphur-1.0.0/dist phosphur-1.0.0/LICENSE
    if ($LASTEXITCODE) {throw 'Failed to unpack Phosphur'}
    tar -xf $Scramjet -C target package/dist/scramjet.js package/dist/scramjet.wasm
    if ($LASTEXITCODE) {throw 'Failed to unpack Scramjet'}
    $root='target/phosphur-1.0.0/dist'
    Copy-Item target/package/dist/scramjet.* "$root/vendor/scramjet/"
    Copy-Item node_modules/@mercuryworkshop/scramjet-controller/dist/controller.*.js "$root/vendor/controller/"
    Copy-Item node_modules/@mercuryworkshop/libcurl-transport/dist/index.js "$root/vendor/transports/libcurl.js"
    node build.mjs
    if ($LASTEXITCODE) {throw 'Build failed'}
    foreach ($file in Get-ChildItem "$root/vendor" -Recurse -File) {
        $original = switch ($file.Directory.Name) {
            'scramjet' { "target/package/dist/$($file.Name)" }
            'controller' { "node_modules/@mercuryworkshop/scramjet-controller/dist/$($file.Name)" }
            'transports' { 'node_modules/@mercuryworkshop/libcurl-transport/dist/index.js' }
            default { throw "Unexpected vendor directory $($file.Directory)" }
        }
        if ((Get-FileHash $original).Hash -ne (Get-FileHash $file.FullName).Hash) {
            throw "Unexpected vendor modification: $($file.Name)"
        }
    }

    New-Item -ItemType Directory -Force "$out/scramjet/package/dist" | Out-Null
    Copy-Item target/package/dist/scramjet.* "$out/scramjet/package/dist/"
    Copy-Item node_modules/@mercuryworkshop/libcurl-transport/LICENSE "$out/AGPL-3.0.txt"
    Copy-Item node_modules/@mercuryworkshop/wisp-js/LICENSE "$out/wisp/LGPL-3.0.txt"
    Copy-Item target/wisp.js "$out/wisp/server.js"
    Copy-Item target/phosphur-1.0.0/LICENSE "$out/Phosphur-LICENSE.txt"
    $archive=[IO.Compression.ZipArchive]::new([IO.File]::Create((Join-Path (Resolve-Path target) 'www.zip')), 'Create')
    try {
        foreach ($file in Get-ChildItem $root -Recurse -File | Sort-Object FullName) {
            $name=[IO.Path]::GetRelativePath((Resolve-Path $root).Path,$file.FullName).Replace('\','/')
            if ($name.StartsWith('vendor/scramjet/')) { continue }
            $entry=$archive.CreateEntry($name)
            $entry.LastWriteTime=[DateTimeOffset]::Parse('2026-01-01T00:00:00Z')
            $stream=$entry.Open()
            try { $stream.Write([IO.File]::ReadAllBytes($file.FullName)) } finally { $stream.Dispose() }
        }
    } finally { $archive.Dispose() }
    Move-Item target/www.zip "$out/www.zip" -Force
} finally { Pop-Location }
