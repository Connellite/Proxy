# Web Proxy assets

Maven packages the files in `server/src/main/resources/webproxy` directly. Node.js is only needed to rebuild the browser and Wisp bundles.

Run from the repository root with PowerShell 7.

```powershell
npm.cmd ci --prefix server/src/webproxy --ignore-scripts --no-audit --no-fund
& ./server/src/webproxy/prepare.ps1
```

For a Scramjet-only update, replace `scramjet/package/dist/scramjet.js` and `scramjet/package/dist/scramjet.wasm` under the resource directory with the matching pair from the release. Update `scramjet` and `scramjetArchiveSha256` in `versions.properties`. For a full rebuild pass the matching archive with `-Scramjet <path>`. The admin panel reads the versions from the same file. To roll back, restore the previous pair and manifest together and repackage the server.

Run `WebProxyAssetsTest` to check the packaged files. After Maven packaging, run `& ./server/src/webproxy/verify.ps1` to compare the JAR and WAR resources against their source bytes. Pass explicit paths with `-Archives` if the target directory contains multiple builds.

## Troubleshooting

Enable DEBUG for `io.github.connellite.proxy.webproxy.wisp.WispTcpStream` to distinguish a failed outbound tunnel from a failure after the tunnel opened.
