# Web Proxy assets

Maven packages the files in `server/src/main/resources/webproxy` directly. Edit `www/transport.js` there and repackage the server to update the transport. Node.js is only needed to rebuild the browser and Wisp bundles.

`prepare.ps1` copies Phosphur and its dependencies into `www/` and generates `www.list` with the paths served by the Web Proxy listener. Keep this list in sync when adding or removing files. Scramjet is loaded separately from `scramjet/package/dist/`.

Run from the repository root with PowerShell 7, Git and Node.js.

```powershell
npm.cmd ci --prefix server/src/webproxy --ignore-scripts --no-audit --no-fund
& ./server/src/webproxy/prepare.ps1
```

Each run extracts a fresh Phosphur distribution. `build.mjs` applies the Git patches in `patches/` to `index.html` and `sw.js` in the staging directory. The minified application uses the replacements in `patches/app.mjs` instead. Each replacement must match exactly once. Review both kinds of patches when updating Phosphur.

For a Scramjet-only update, replace `scramjet/package/dist/scramjet.js` and `scramjet/package/dist/scramjet.wasm` under the resource directory with the matching pair from the release. Update `scramjet` and `scramjetArchiveSha256` in `versions.properties`. For a full rebuild pass the matching archive with `-Scramjet <path>`. The admin panel reads the versions from the same file. To roll back, restore the previous pair and manifest together and repackage the server.

Run `WebProxyAssetsTest` to check the resources on the server classpath.

## Troubleshooting

Enable DEBUG for `io.github.connellite.proxy.webproxy.wisp.WispTcpStream` to distinguish a failed outbound tunnel from a failure after the tunnel opened.
