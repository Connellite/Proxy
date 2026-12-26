# Web Proxy assets

Maven packages the files in `server/src/main/resources/webproxy` directly. Node.js is only needed to rebuild the browser and Wisp bundles.

Run from the repository root with PowerShell 7.

```powershell
npm.cmd ci --prefix server/src/webproxy --ignore-scripts --no-audit --no-fund
& ./server/src/webproxy/prepare.ps1
```

For a Scramjet-only update, replace `scramjet/package/dist/scramjet.js` and `scramjet/package/dist/scramjet.wasm` under the resource directory with the matching pair from the release. Update `scramjet` and `scramjetArchiveSha256` in `versions.properties`. For a full rebuild pass the matching archive with `-Scramjet <path>`. The admin panel reads the versions from the same file. To roll back, restore the previous pair and manifest together and repackage the server.

Run `WebProxyAssetsTest` to check the packaged files. After Maven packaging, run `& ./server/src/webproxy/verify.ps1` to compare the JAR and WAR resources against their source bytes. Pass explicit paths with `-Archives` if the target directory contains multiple builds.

## Optional browser check

The browser test uses a temporary listener bound to 127.0.0.1, test credentials, a direct route and a fresh headless Chrome profile. It contacts example.com, youtube.com and www.google.com. It does not read the application database. Use an environment where direct access is permitted. With `$maven` pointing to IntelliJ IDEA's bundled Maven, run the following from the repository root.

```powershell
npm.cmd install --prefix server/target/web-probe playwright-core@1.56.1 --no-audit --no-fund --ignore-scripts
& $maven -pl server -am test '-Dtest=WebProxyBrowserTest' '-Dwebproxy.browser=true' '-Dsurefire.failIfNoSpecifiedTests=false'
```

See `server/target/web-probe/output.log` for the HTTP results. When the deployed instance fails, enable DEBUG for `io.github.connellite.proxy.webproxy.wisp.WispTcpStream` to distinguish a failed outbound tunnel from a failure after the tunnel opened. The browser alone cannot identify the cause of an early close.
