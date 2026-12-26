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
