import assert from 'node:assert/strict';
import {spawn, execFileSync} from 'node:child_process';
import {randomBytes, createHash, X509Certificate} from 'node:crypto';
import {once} from 'node:events';
import {mkdirSync, mkdtempSync, readFileSync, writeFileSync, copyFileSync, renameSync, openSync, closeSync, statSync} from 'node:fs';
import {createServer} from 'node:http';
import {connect} from 'node:net';
import {join, resolve} from 'node:path';
import {fileURLToPath} from 'node:url';
import {DatabaseSync} from 'node:sqlite';
import {setTimeout as delay} from 'node:timers/promises';
import {chromium} from '../../../target/web-probe/node_modules/playwright-core/index.mjs';

const mode = process.argv[2];
const native = mode === '--native';
// The Spring admin MBean is absent when the bean graph is fixed at build time.
const aot = native || mode === '--aot';
const standalone = aot || mode === '--jar-only';
const [artifact, war, home] = (standalone ? process.argv.slice(3,4) : process.argv.slice(2,5)).map(p => resolve(p));
assert(artifact && (standalone || (war && home)), 'Expected JAR, WAR and Tomcat directory, or --native/--aot/--jar-only <file>');
console.log('Artifact',artifact,'bytes',statSync(artifact).size);
const target = fileURLToPath(new URL('../../../target/',import.meta.url));
const root = mkdtempSync(join(target,'distribution-'));
const local = '127.0.0.1';
const password = randomBytes(18).toString('hex');
const read = file => readFileSync(file, 'utf8');
const ports = {};
const testAddress = '192.0.2.1:80';
const site = 'route.test';
const hosts = join(root,'hosts');
writeFileSync(hosts,'127.0.0.1 localhost\n192.0.2.1 '+site+'\n');
const baseline = join(root, 'disabled');
console.log(root);

async function waitFor(test, label, timeout = 60000) {
    const end = Date.now() + timeout;
    while (!await test()) {
        if (Date.now() > end) throw Error('Timeout waiting for ' + label);
        await delay(150);
    }
}

function listening(port) {
    return new Promise(resolve => {
        const s = connect(port, local);
        s.on('connect', () => { s.destroy(); resolve(true); });
        s.on('error', () => resolve(false));
    });
}

async function setupPorts() {
    const reserved = [];
    for (const name of ['admin','web','http','socks','shutdown']) {
        const s = createServer().listen(0, local);
        await once(s, 'listening');
        ports[name] = s.address().port;
        reserved.push(s);
    }
    for (const s of reserved) s.close();
    console.log(ports);
}

function certificate(base) {
    const pem = join(base, 'cert.pem');
    const key = join(base, 'key.pem');
    execFileSync(process.env.OPENSSL || 'openssl', ['req','-x509','-newkey','rsa:2048','-nodes',
        '-keyout',key,'-out',pem,'-days','1','-subj','/CN=localhost','-addext','subjectAltName=DNS:localhost'],
        {stdio:'ignore'});
    return {pem:read(pem),key:read(key)};
}

function fixture(base, inner) {
    const {pem,key} = certificate(base);
    const config = {
        http_enabled:true, http_bind_host:local, http_port:ports.http, http_auth_required:true,
        socks_enabled:true, socks_bind_host:local, socks_port:ports.socks, socks_auth_required:true,
        web_proxy_enabled:true, web_proxy_http_test_mode:false, web_proxy_bind_host:local,
        web_proxy_port:ports.web, web_proxy_server_name:'localhost', web_proxy_custom_certificate:true,
        web_proxy_certificate_chain:pem, web_proxy_private_key:key, web_proxy_wisp_tls_enabled:inner
    };
    const source = new DatabaseSync(join(baseline,'data/proxy.db'), {readOnly:true});
    const db = new DatabaseSync(join(base,'data/proxy.db'));
    try {
        for (const table of ['config','proxy_role','proxy_users','user_role','upstream_proxies']) {
            db.exec(source.prepare("SELECT sql FROM sqlite_master WHERE lower(name)=? AND type='table'").get(table).sql);
        }
        for (const [name,value] of Object.entries(config)) {
            db.prepare('INSERT INTO config VALUES (?,?)').run(name,String(value));
        }
        const {password_hash} = source.prepare("SELECT password_hash FROM proxy_users WHERE usr_id='admin'").get();
        db.prepare("INSERT INTO proxy_role (rol_id,rol_active) VALUES ('ROLE_USER','T')").run();
        for (const id of ['reader','second']) {
            db.prepare('INSERT INTO proxy_users (usr_id,password_hash,max_connections) VALUES (?,?,1)').run(id,password_hash);
            db.prepare("INSERT INTO user_role (username,ur_role) VALUES (?,'ROLE_USER')").run(id);
        }
        db.prepare("INSERT INTO upstream_proxies (host,port,name,type,selected) VALUES (?,?,'test','HTTP','T')")
            .run(local,upstream.address().port);
    } finally { db.close(); source.close(); }
    return createHash('sha256').update(new X509Certificate(pem).publicKey.export({type:'spki',format:'der'})).digest('base64');
}

const stopToken = randomBytes(24).toString('hex');
function start(base, external) {
    const args = ['-Xmx768m','-Dlogging.level.io.github.connellite.proxy.webproxy=DEBUG','-Djdk.net.hosts.file='+hosts,'-Dserver.address='+local,
        '-Dserver.port='+ports.admin, '-Dproxy.data-dir='+join(base,'data')];
    if (!native) args.push('-XX:ActiveProcessorCount=4');
    if (mode === '--aot') args.push('-Dspring.aot.enabled=true');
    if (external) {
        for (const dir of ['conf','webapps','temp','work','logs']) mkdirSync(join(base,dir));
        for (const name of ['web.xml','catalina.properties','logging.properties']) {
            copyFileSync(join(home,'conf',name),join(base,'conf',name));
        }
        // Keep any JAR handles held by a Windows class loader outside the deployment directory.
        writeFileSync(join(base,'conf/context.xml'),'<Context antiResourceLocking="true"/>');
        writeFileSync(join(base,'conf/server.xml'),'<Server address="'+local+'" port="'+ports.shutdown+'" shutdown="'+stopToken+'">'+
            '<Service name="Catalina"><Connector address="'+local+'" port="'+ports.admin+'"/>'+
            '<Engine name="Catalina" defaultHost="localhost" backgroundProcessorDelay="1">'+
            '<Host name="localhost" appBase="webapps" autoDeploy="true" unpackWARs="true"/>'+
            '</Engine></Service></Server>');
        copyFileSync(war,join(base,'webapps/ROOT.war'));
        args.push('-Djava.util.logging.manager=org.apache.juli.ClassLoaderLogManager',
            '-Djava.util.logging.config.file='+join(base,'conf/logging.properties'),
            '-Dcatalina.base='+base,'-Dcatalina.home='+home,'-Djava.io.tmpdir='+join(base,'temp'),
            '--add-opens=java.base/java.io=ALL-UNNAMED','--add-opens=java.base/java.lang=ALL-UNNAMED','--add-opens=java.base/java.util=ALL-UNNAMED',
            '--add-opens=java.base/sun.nio.ch=ALL-UNNAMED','--add-opens=java.rmi/sun.rmi.transport=ALL-UNNAMED',
            '-cp',join(home,'bin/*'),'org.apache.catalina.startup.Bootstrap','start');
    } else if (!native) {
        if (!aot) args.push('-Dspring.application.admin.enabled=true');
        args.push('-jar',artifact);
    }
    const fd = openSync(join(base,'server.log'),'w');
    const child = spawn(native ? artifact : 'java',args,{cwd:base,windowsHide:true,stdio:['ignore',fd,fd],
        env:{...process.env,PROXY_BOOTSTRAP_ADMIN_PASSWORD:password}});
    closeSync(fd);
    child.done = once(child,'exit');
    console.log(native ? 'Native' : 'Java',child.pid,base);
    return child;
}

async function stop(child, external) {
    let shutdownError;
    if (external && child.exitCode === null) {
        const s = connect(ports.shutdown,local,()=>s.end(stopToken+'\n'));
        s.on('error',()=>{});
        await Promise.race([child.done,delay(30000,null,{ref:false})]);
        if (child.exitCode !== 0) shutdownError = Error('Tomcat did not stop gracefully');
    }
    if (!external && !aot && child.exitCode === null) {
        try {
            const source = fileURLToPath(new URL('StopJar.java',import.meta.url));
            execFileSync('java',['--add-modules','jdk.attach',source,String(child.pid)],{windowsHide:true,timeout:20000});
            await waitFor(async()=>!await listening(ports.web) && !await listening(ports.admin),'Spring shutdown',12000);
        } catch (e) { shutdownError = e; }
    }
    if (child.exitCode === null) child.kill();
    if (aot) {
        await Promise.race([child.done,delay(15000,null,{ref:false})]);
        if (child.exitCode === null && child.signalCode === null) {
            child.kill('SIGKILL');
            shutdownError = Error('AOT process did not exit');
        }
    }
    await child.done;
    for (const port of Object.values(ports)) await waitFor(async()=>!await listening(port),'port release '+port,5000);
    if (shutdownError) throw shutdownError;
}

async function bootstrap() {
    mkdirSync(baseline);
    const child = start(baseline,false);
    try {
        await waitFor(()=>{
            if (child.exitCode !== null) throw Error('Bootstrap failed, see '+join(baseline,'server.log'));
            return read(join(baseline,'server.log')).includes('Created default admin account');
        },'bootstrap');
        assert(!await listening(ports.web));
        await waitFor(()=>read(join(baseline,'server.log')).includes('Web Proxy disabled'),'disabled listener');
    } finally { await stop(child,false); }
}
await setupPorts();
await bootstrap();

let hits = 0;
const upstream = createServer();
upstream.on('connect', (req, socket) => {
    socket.on('error', () => {});
    if (req.url !== testAddress) return socket.destroy();
    socket.write('HTTP/1.1 200 Connection established\r\n\r\n');
    let request = '';
    socket.on('data', chunk => {
        request += chunk;
        if (!request.includes('\r\n\r\n')) return;
        socket.removeAllListeners('data');
        hits++;
        if (request.includes('/abort')) return socket.destroy();
        const body = '<html><body>'+'x'.repeat(32768)+' Route verified</body></html>';
        socket.write('HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nConnection: close\r\nContent-Length: '+body.length+'\r\n\r\n');
        socket.write(body.slice(0,16384));
        setTimeout(() => socket.end(body.slice(16384)),300);
    });
});

async function legacy(scheme, port) {
    const before = hits;
    const curl = spawn('curl',['-q','--config','-','--noproxy','','--max-time','10','--silent','--show-error',
        '--proxy',scheme+'://'+local+':'+port,'http://'+testAddress+'/'],{windowsHide:true});
    const result = once(curl,'exit');
    curl.stdin.end('proxy-user = "reader:'+password+'"\n');
    let body = '';
    for await (const chunk of curl.stdout) body += chunk;
    assert.equal((await result)[0],0);
    assert(body.endsWith('Route verified</body></html>'),scheme+' response '+body.slice(0,100));
    assert.equal(hits,before+1);
}

async function login(browser, username) {
    const page = await browser.newPage();
    page.on('pageerror', e => console.error(e.message.slice(0,150)));
    page.on('console', m => { if (m.type()==='error') console.error(m.text().slice(0,150)); });
    await page.goto('https://localhost:'+ports.web+'/');
    await page.fill('[name=username]',username);
    await page.fill('[name=password]',password);
    const response = page.waitForResponse(r => r.url().endsWith('/login'));
    await page.click('button');
    assert.equal((await response).status(),303);
    await page.waitForFunction(()=>navigator.serviceWorker.controller && window.transportReady);
    return page;
}

async function rejectUntrustedCertificate(page) {
    // Use a different trust anchor inside Wisp, leaving the outer Chrome certificate pin intact.
    const wrongRoot = certificate(root).pem;
    await page.evaluate(async pem=>{
        const frame = document.createElement('iframe');
        frame.hidden = true;
        document.body.appendChild(frame);
        try {
            const child = frame.contentWindow;
            const script = child.document.createElement('script');
            script.src = '/client.js';
            await new Promise((resolve,reject)=>{
                script.onload = resolve;
                script.onerror = reject;
                child.document.head.appendChild(script);
            });
            const url = 'wss://'+location.host+'/wisp/';
            child.install(pem,url);
            await new Promise((resolve,reject)=>{
                const ws = new child.WebSocket(url);
                const timer = setTimeout(()=>reject(Error('TLS did not close')),12000);
                ws.onopen = ()=>reject(Error('Untrusted inner certificate accepted'));
                ws.onclose = ()=>{ clearTimeout(timer); resolve(); };
            });
        } finally { frame.remove(); }
    },wrongRoot);
}

async function checks(browser, inner) {
    await legacy('http',ports.http);
    await legacy('socks5',ports.socks);
    const [page,second] = await Promise.all(['reader','second'].map(id=>login(browser,id)));
    assert.equal(await page.evaluate(async()=>!!(await (await fetch('/config')).text())),inner);
    if (inner) {
        await rejectUntrustedCertificate(page);
        await second.evaluate(()=>new Promise((resolve,reject)=>{
            const ws = new WebSocket('wss://'+location.host+'/wisp/');
            ws.binaryType = 'arraybuffer';
            const timeout = setTimeout(()=>reject(Error('plaintext remained open')),12000);
            let opened = false;
            ws.onopen = ()=>{
                opened = true;
                ws.send(new Uint8Array([1,1,0,0,0,1,80,0,65]));
            };
            ws.onmessage = e=>{ if(new Uint8Array(e.data)[0]===3) reject(Error('plaintext accepted')); };
            ws.onclose = ()=>{ clearTimeout(timeout); opened ? resolve() : reject(Error('upgrade failed')); };
        }));
    }
    const before = hits;
    const start = Date.now();
    await Promise.all([page,second].map(async p=>{
        const bar = p.getByLabel('Search or enter address',{exact:true}).first();
        await bar.fill('http://'+site+'/');
        await bar.press('Enter');
        await p.waitForFunction(()=>Array.from(document.querySelectorAll('iframe'))
            .some(f=>f.contentDocument?.body?.innerText.includes('Route verified')));
    }));
    assert(hits>=before+2);
    console.log('Navigation ms',Date.now()-start,'hits',hits-before);
    const blocked = await page.evaluate(async()=>new Promise((resolve,reject)=>{
        const ws = new WebSocket('wss://'+location.host+'/wisp/');
        ws.onopen = ()=>reject(Error('limit bypassed'));
        ws.onerror = ()=>resolve(true);
        setTimeout(()=>reject(Error('no response')),5000);
    }));
    assert(blocked);
    await page.evaluate(async()=>{ await fetch('/logout',{method:'POST'}); });
    assert.equal(await page.evaluate(async()=>(await fetch('/config')).status),401);
    await page.close();
    const again = await login(browser,'reader');
    const beforeRetry = hits;
    const retry = await again.evaluate(async host=>{
        await window.transportReady;
        const client = new LibcurlTransport.LibcurlClient({wisp:'wss://'+location.host+'/wisp/'});
        await client.init();
        async function request(path) {
            const response = await client.request(new URL('http://'+host+path),'GET',null,[],undefined);
            return (await new Response(response.body).text()).endsWith('Route verified</body></html>');
        }
        try { await request('/abort'); return false; } catch {}
        return request('/retry');
    },site);
    assert(retry && hits>=beforeRetry+2);
}

function inspect(pid) {
    const jcmd = cmd=>execFileSync('jcmd',[String(pid),cmd],{encoding:'utf8',maxBuffer:16777216,windowsHide:true});
    const threads = jcmd('Thread.print').split('\n').filter(l=>/^"(defaultEventExecutor|multiThreadIoEventLoopGroup)/.test(l));
    // Graal 24.1.2 keeps a static Context.EMPTY wrapper. Count actual engines' contexts and Wisp sessions.
    const contexts = jcmd('GC.class_histogram').split('\n').filter(l=>/ (com\.oracle\.truffle\.polyglot\.PolyglotContextImpl|io\.github\.connellite\.proxy\.webproxy\.WispSession)\s*$/.test(l));
    console.log('Heap',jcmd('GC.heap_info').split('\n')[1]);
    console.log('Netty threads',threads.length,'contexts',contexts);
    return {threads,contexts};
}

async function run(external) {
    let child;
    const base = join(root, external?'war':native?'native':'jar');
    mkdirSync(base);
    mkdirSync(join(base,'data'));
    const archive = join(base,'webapps/ROOT.war');
    const parked = join(base,'parked.war');
    try {
        const modes = process.argv.includes('--tls-first') ? [true,false] : [false,true];
        for (const [index,inner] of modes.entries()) {
            if (index) renameSync(join(base,'data/proxy.db'),join(base,'first.db'));
            const pin = fixture(base,inner);
            const t = Date.now();
            if (!child) child = start(base,external);
            else renameSync(parked,archive);
            await waitFor(async()=>{
                if (child.exitCode!==null) throw Error('Java exited');
                return listening(ports.web);
            },'web port',150000);
            console.log('Inner TLS',inner,'startup ms',Date.now()-t);
            const browser = await chromium.launch({channel:'chrome',headless:true,args:['--ignore-certificate-errors-spki-list='+pin]});
            try {
                await checks(browser,inner);
                const rss = process.platform === 'win32'
                    ? Number(execFileSync('powershell.exe',['-NoProfile','-Command','(Get-Process -Id '+child.pid+').WorkingSet64'],{windowsHide:true}))
                    : 1024 * Number(execFileSync('ps',['-o','rss=','-p',String(child.pid)]));
                console.log('Resident bytes',rss);
                if (!native) {
                    const live = inspect(child.pid);
                    assert(live.threads.length > 0);
                    assert(live.contexts.some(l=>/\s2\s+\d+\s+com\.oracle\.truffle\.polyglot\.PolyglotContextImpl/.test(l)));
                }
                if (external) {
                    renameSync(archive,parked);
                    await waitFor(async()=>!await listening(ports.web),'undeploy');
                    await delay(3500);
                    const {contexts,threads} = inspect(child.pid);
                    assert.equal(contexts.length,0);
                    assert.equal(threads.length,0);
                }
            } finally { await browser.close(); }
            if (!external) {
                const running = child;
                child = null;
                await stop(running,false);
            }
        }
        if (external) {
            renameSync(join(base,'data/proxy.db'),join(base,'second.db'));
            renameSync(parked,archive);
            await waitFor(()=>read(join(base,'server.log')).includes('Web Proxy disabled'),'disabled WAR',150000);
            // The listener's disabled message precedes the end of startup and async host metrics warm-up.
            await delay(5000);
            assert(!await listening(ports.web));
        }
    } finally { if (child) await stop(child,external); }
}

upstream.listen(0,local);
await once(upstream,'listening');
try {
    if (!process.argv.includes('--war-only')) await run(false);
    if (!standalone) await run(true);
} finally { upstream.close(); }
console.log('Distribution checks passed');
