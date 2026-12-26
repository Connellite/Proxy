param([string[]]$Archives)

function Read-ImageMetadata($Zip, $Name) {
    $entry = $Zip.GetEntry("META-INF/native-image/io.github.connellite/proxy/$Name-config.json")
    if (!$entry) { throw "Missing Spring AOT $Name metadata" }
    $reader = [IO.StreamReader]::new($entry.Open())
    try { return $reader.ReadToEnd() | ConvertFrom-Json } finally { $reader.Dispose() }
}
$ErrorActionPreference = 'Stop'
$server = (Resolve-Path "$PSScriptRoot/../..").Path
if (!$Archives) {
    $Archives = (Get-ChildItem "$server/target/proxy*.?ar" -File |
        Where-Object Name -Match '^proxy-[0-9.]+(-spring-3|-native)?\.(jar|war)$').FullName
}
if (!$Archives) { throw 'No packaged application found' }
foreach ($file in $Archives) {
    $prefix = if ($file.EndsWith('.war')) { 'WEB-INF/classes/' } else { 'BOOT-INF/classes/' }
    $zip = [IO.Compression.ZipFile]::OpenRead((Resolve-Path -LiteralPath $file).Path)
    try {
        $libraries = $zip.Entries.FullName -match '^(WEB|BOOT)-INF/lib/'
        foreach ($module in 'truffle-api', 'polyglot', 'js-language') {
            if (!($libraries -match "/$module-[0-9].*\.jar$")) { throw "Missing $module in $file" }
        }
        if ($file.EndsWith('.war') -and ($libraries -match '/truffle-runtime-.*\.jar$')) {
            throw "WAR must use the interpreter to allow redeployment in the same JVM: $file"
        }
        $native = $file.EndsWith('-native.jar')
        if ($native) {
            $bc = $zip.GetEntry('META-INF/native-image/io.github.connellite/proxy-bouncycastle/native-image.properties')
            if (!$bc) { throw "Missing Bouncy Castle Native Image configuration in $file" }
            $reader = [IO.StreamReader]::new($bc.Open())
            try { $options = $reader.ReadToEnd() } finally { $reader.Dispose() }
            if (!$options.Contains('--features=io.github.connellite.proxy.config.feature.BouncyCastleFeature') -or
                !$options.Contains('--initialize-at-build-time=org.bouncycastle')) {
                throw "Missing Bouncy Castle registration at image build time in $file"
            }
            $patterns = (Read-ImageMetadata $zip 'resource').resources.includes.pattern
            $types = (Read-ImageMetadata $zip 'reflect').name
            foreach ($cache in 'SSLMSW','SSMSW','PSWMS') {
                if ($types -notcontains "com.github.benmanes.caffeine.cache.$cache") {
                    throw "Missing Web Proxy cache metadata for $cache in $file"
                }
            }
            $sdk = @($libraries -match '/nativeimage-[0-9].*\.jar$')
            if ($sdk.Count -ne 1) { throw "Expected a single Native Image SDK in $file" }
            $version = $sdk[0] -replace '^.*/nativeimage-|\.jar$',''
            foreach ($module in 'truffle-api','truffle-runtime','polyglot','js-language','regex') {
                if ($libraries -notcontains "BOOT-INF/lib/$module-$version.jar") {
                    throw "Missing $module matching SDK $version in $file"
                }
            }
        }
        foreach ($name in 'static/webproxy/login.html','webproxy/versions.properties','webproxy/www.zip',
                'webproxy/wisp/server.js','webproxy/scramjet/package/dist/scramjet.js','webproxy/scramjet/package/dist/scramjet.wasm') {
            if ($native -and $patterns -notcontains "\Q$name\E") {
                throw "Missing AOT resource hint for $name in $file"
            }
            $entry = $zip.GetEntry($prefix + $name)
            if (!$entry) { throw "Missing $name in $file" }
            $stream = $entry.Open()
            try { $actual = (Get-FileHash -InputStream $stream).Hash } finally { $stream.Dispose() }
            if ($actual -ne (Get-FileHash "$server/src/main/resources/$name").Hash) {
                throw "Resource mismatch for $name in $file"
            }
        }
        Write-Output "Verified Web Proxy resources in $file"
    } finally { $zip.Dispose() }
}
