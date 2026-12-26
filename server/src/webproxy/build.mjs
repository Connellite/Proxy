import {build} from 'esbuild';
import {readFileSync, writeFileSync, copyFileSync} from 'node:fs';
const root = 'target/phosphur-1.0.0/dist/';
const app = root+'_astro/App.DMjxRgLA.js';
function replace(file, match, replacement) {
    const source = readFileSync(file, 'utf8');
    if (source.split(match).length !== 2) throw Error('Unexpected Phosphur 1.0.0 layout: '+match);
    writeFileSync(file, source.replace(match, replacement));
}
await build({entryPoints:['client.js'], bundle:true, alias:{crypto:'./crypto.js'}, platform:'browser',
    outfile:'target/client.js', format:'iife'});
await build({entryPoints:['server.js'], bundle:true, alias:{crypto:'./crypto.js'}, platform:'browser',
    outfile:'target/wisp.js',format:'iife',platform:'browser',minify:true,legalComments:'eof'});

copyFileSync('target/client.js',root+'client.js');
copyFileSync('transport.js',root+'transport.js');
replace(root+'index.html','</body>','<script src="/transport.js"></script></body>');
replace(app,'await ut(ot.transport);','await window.transportReady;');
replace(app,'xe(h(r).wispUrl,location)','be(location)');
replace(app,'<section aria-labelledby="s-connection">','<section hidden aria-labelledby="s-connection">');
replace(app,'return new ht(i,e)','window.attachController(i);return new ht(i,e)');
// Phosphur already waits for late registrations. Ask the matching tab to reconnect
// once if the controller ignored a revival during its startup guard interval.
replace(root+'sw.js','const deadline = Date.now() + REGISTER_TIMEOUT;',`
  const deadline = Date.now() + REGISTER_TIMEOUT;
  const wake = setTimeout(async () => {
    if ($scramjetController.shouldRoute(event)) return;
    for (const client of await clients.matchAll({type:'window'})) {
      if (new URL(client.url).pathname === '/') {
        client.postMessage({missingController: new URL(event.request.url).pathname.split('/').slice(0,4).join('/')+'/'});
      }
    }
  }, 400);`);
replace(root+'sw.js','if ($scramjetController.shouldRoute(event)) return $scramjetController.route(event);',
    'if ($scramjetController.shouldRoute(event)) { clearTimeout(wake); return $scramjetController.route(event); }');
// Do not consume a second connection permit for Phosphur's health indicator.
const shell = readFileSync(app,'utf8').replace(/function Fn\(e,t=Pn\)[\s\S]*?function In\(e\)/,
    `async function Fn(){
        const start=performance.now();
        try {
            if ((await fetch('/config',{cache:'no-store'})).ok)
                return {state:'online',latency:Math.round(performance.now()-start)};
        } catch {}
        return {state:'offline'};
    }function In(e)`);
if (shell.includes('new WebSocket(e)') || !shell.includes("fetch('/config'")) throw Error('Unexpected health probe');
writeFileSync(app,shell);
const index=root+'index.html';
writeFileSync(index,readFileSync(index,'utf8').replace('</body>',
    '<form method="post" action="/logout" style="position:fixed;right:12px;bottom:10px;z-index:10000"><button>Sign out</button></form></body>'));
