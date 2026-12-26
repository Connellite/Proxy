# Web Proxy assets

Maven packages the files in `server/src/main/resources/webproxy` directly. Node.js is only needed to rebuild the browser and Wisp bundles.

Run from the repository root with PowerShell 7.

```powershell
npm.cmd ci --prefix server/src/webproxy --ignore-scripts --no-audit --no-fund
& ./server/src/webproxy/prepare.ps1
```

For a Scramjet-only update, replace `scramjet/package/dist/scramjet.js` and `scramjet/package/dist/scramjet.wasm` under the resource directory with the matching pair from the release. Update the version and checksum in `prepare.ps1` and the version label in SettingsPage before the next rebuild.
