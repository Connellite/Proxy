param([string[]]$Archives)
$ErrorActionPreference = 'Stop'
$server = (Resolve-Path "$PSScriptRoot/../..").Path
if (!$Archives) {
    $Archives = (Get-ChildItem "$server/target/proxy*.?ar" -File |
        Where-Object Name -Match '^proxy-[0-9.]+(-spring-3)?\.(jar|war)$').FullName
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
        foreach ($name in 'static/webproxy/login.html','webproxy/versions.properties','webproxy/www.zip',
                'webproxy/wisp/server.js','webproxy/scramjet/package/dist/scramjet.js','webproxy/scramjet/package/dist/scramjet.wasm') {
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
