import {chromium} from '../../../target/web-probe/node_modules/playwright-core/index.mjs';
const browser = await chromium.launch({channel:'chrome',headless:true});
try {
    const page = await browser.newPage();
    page.on('console',m=>console.log('chrome',m.text().slice(0,140)));
    page.on('pageerror',e=>console.log('page error',e.message));
    page.on('response',r=>{if(r.status()>=400 || r.url().includes('/~/sj/'))console.log('response',r.status(),r.url().slice(0,90));});
    const host = '127.0.0.1:'+process.argv[2];
    await page.goto('http://'+host);
    await page.fill('[name=username]','reader');
    await page.fill('[name=password]','pass');
    await page.click('button');
    await page.waitForFunction(()=>navigator.serviceWorker.controller && window.transportReady);
    const bar = page.getByLabel('Search or enter address',{exact:true}).first();
    await bar.fill('https://example.com/');
    await bar.press('Enter');
    await page.waitForFunction(()=>Array.from(document.querySelectorAll('iframe'))
        .some(f=>/documentation examples|Example Domain/i.test(f.contentDocument?.body?.innerText || '')),undefined,{timeout:16000}).catch(async e=>{
        console.log('frames',await page.evaluate(()=>Array.from(document.querySelectorAll('iframe'),f=>f.contentDocument?.body?.innerText.slice(0,200))));
        throw e;
    });
    console.log('Phosphur HTTPS navigation passed');
    await page.reload();
    await page.waitForFunction(()=>window.transportReady);
    await page.evaluate(async host=>{
        await window.transportReady;
        window.client=new LibcurlTransport.LibcurlClient({wisp:'ws://'+host+'/wisp/'});
        await client.init();
    },host);
    for (const url of ['http://example.com/','https://example.com/','https://youtube.com/','https://www.google.com/']) {
        try {
            console.log('probe',url,await page.evaluate(async url=>{
                const r=await client.request(new URL(url),'GET',null,[],undefined);
                if (r.status < 200 || r.status >= 400) throw Error("HTTP "+r.status);
                return [r.status,(await new Response(r.body).arrayBuffer()).byteLength];
            },url));
        } catch(e) {console.log('probe',url,e.message.split('\n')[0]);process.exitCode=1;}
    }
} finally {await browser.close();}
