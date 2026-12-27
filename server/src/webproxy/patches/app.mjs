// Phosphur 1.0.0 ships the entire application on one minified line.
export const appReplacements = [
    ['await ut(ot.transport);', 'await window.transportReady;'],
    ['xe(h(r).wispUrl,location)', 'be(location)'],
    ['<section aria-labelledby="s-connection">', '<section hidden aria-labelledby="s-connection">'],
    ['return new ht(i,e)', 'window.attachController(i);return new ht(i,e)'],
    // Restored tabs have blank frames until Phosphur can navigate them through the controller.
    [
        'let e=await gt(n(()=>h(i)));X.setRuntime(e)}catch(e){',
        'window.proxyStartup.start();let e=await gt(n(()=>h(i)));X.setRuntime(e);window.proxyStartup.finish()}catch(e){window.proxyStartup.fail();',
    ],
    // Do not consume a second connection permit for Phosphur's health indicator.
    [
        /function Fn\(e,t=Pn\)[\s\S]*?function In\(e\)/g,
        `async function Fn(){
        const start=performance.now();
        try {
            if ((await fetch('/config',{cache:'no-store'})).ok)
                return {state:'online',latency:Math.round(performance.now()-start)};
        } catch {}
        return {state:'offline'};
    }function In(e)`,
    ],
];
