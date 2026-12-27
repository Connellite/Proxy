
window.proxyStartup = (() => {
    const panel = document.getElementById('proxy-startup');
    const message = panel.querySelector('[role="status"]');
    const retry = panel.querySelector('button');
    const ru = document.cookie.split(';').some(value => value.trim() === 'proxyLocale=ru');
    retry.textContent = ru ? 'Перезагрузить' : 'Reload';
    retry.onclick = () => location.reload();
    let timer;
    const started = performance.now();
    const timings = {};
    function mark(stage) {
        timings[stage] = Math.round(performance.now() - started);
    }
    function update() {
        message.textContent = 'libcurl.js' in timings
            ? (ru ? 'Запуск Web Proxy…' : 'Starting Web Proxy…')
            : (ru ? 'Загрузка libcurl…' : 'Loading libcurl…');
    }
    return {
        mark,
        start() {
            document.querySelector('main.viewport').appendChild(panel);
            if ('transportError' in timings) return;
            panel.classList.remove('failed');
            retry.hidden = true;
            update();
            clearTimeout(timer);
            timer = setTimeout(() => {
                retry.hidden = false;
                console.info('Web Proxy still starting (completed stages in ms)', {...timings});
            }, 15000);
        },
        loaded() {
            mark('libcurl.js');
            if (!panel.classList.contains('failed')) update();
        },
        finish() {
            clearTimeout(timer);
            panel.remove();
            mark('ready');
            if (timings.ready >= 15000) console.info('Web Proxy startup (ms)', {...timings});
            else console.debug('Web Proxy startup (ms)', {...timings});
        },
        fail() {
            clearTimeout(timer);
            panel.classList.add('failed');
            message.textContent = ru ? 'Не удалось запустить Web Proxy' : 'Web Proxy failed to start';
            retry.hidden = false;
        }
    };
})();

window.attachController = controller => {

    let last = -Infinity;
    navigator.serviceWorker.addEventListener('message', event => {
        if (event.source !== navigator.serviceWorker.controller || !event.data?.missingController) return;
        if (event.data.missingController !== controller.prefix || !controller.guardServiceWorkerRevive) return;
        if (performance.now() - last < 500) return;
        last = performance.now();
        controller.setupMessagePort();
        console.log('Reconnected controller during startup');
    });
};
window.transportReady = (async () => {
    const iframe = document.createElement('iframe');
    iframe.hidden = true;
    document.body.appendChild(iframe);
    const child = iframe.contentWindow;
    async function script(src) {
        const tag = child.document.createElement('script');
        tag.fetchPriority = 'high';
        tag.src = src;
        const clock = child.performance;
        const start = clock.now();
        await new Promise((resolve,reject) => {
            tag.onload = resolve;
            tag.onerror = () => reject(new Error('Failed to load ' + src));
            child.document.head.appendChild(tag);
        });
        // The script belongs to the hidden iframe, so use its resource timeline and time origin.
        const end = clock.now();
        const entry = clock.getEntriesByName(tag.src, 'resource').at(-1);
        const details = {totalMs: Math.round(end - start)};
        if (entry?.requestStart >= start && entry.responseStart >= entry.requestStart && entry.responseEnd) {
            details.beforeRequestMs = Math.round(entry.requestStart - start);
            details.firstByteMs = Math.round(entry.responseStart - entry.requestStart);
            details.downloadMs = Math.round(entry.responseEnd - entry.responseStart);
            details.afterDownloadMs = Math.round(end - entry.responseEnd);
            details.transferBytes = entry.transferSize;
            details.decodedBytes = entry.decodedBodySize;
        }
        if (details.totalMs >= 1000) console.info('Web Proxy script', src, details);
        else console.debug('Web Proxy script', src, details);
    }

    async function configureWisp() {
        const config = await fetch('/config',{cache:'no-store'});
        if (!config.ok) throw Error('Web Proxy configuration unavailable');
        const pem = await config.text();
        window.proxyStartup.mark('config');
        if (pem) {
            await script('/client.js');
            child.install(pem, 'wss://' + location.host + '/wisp/');
        }
    }

    // libcurl opens WebSocket on the first request. Publish its client only after TLS is installed.
    await Promise.all([
        script('/vendor/transports/libcurl.js').then(window.proxyStartup.loaded),
        configureWisp().then(() => window.proxyStartup.mark('wispConfigured'))
    ]);
    // The controller discovers transferable streams using the shell realm's instanceof.
    // Keep the body streaming and forward cancellation to libcurl.
    window.LibcurlTransport = {
        LibcurlClient: class extends child.LibcurlTransport.LibcurlClient {
            async init() {
                window.proxyStartup.mark('initStarted');
                await super.init();
                window.proxyStartup.mark('libcurlReady');
            }

            async request(remote, method, body, ...rest) {
                // libcurl sets duplex: "half" only for streams from its own iframe.
                if (body instanceof ReadableStream) {
                    body = body.pipeThrough(new child.TransformStream());
                }
                const response = await super.request(remote, method, body, ...rest);
                if (response.body instanceof child.ReadableStream) {
                    const reader = response.body.getReader();
                    response.body = new ReadableStream({
                        async pull(controller) {
                            const {done,value} = await reader.read();
                            if (done) controller.close();
                            else controller.enqueue(new Uint8Array(value));
                        },
                        cancel(reason) { return reader.cancel(reason); }
                    });
                }
                return response;
            }
        }
    };
    return child.WebSocket;
})();
// The scripts can fail before Phosphur starts awaiting the transport.
window.transportReady.catch(error => {
    console.error('Web Proxy transport failed to load', error);
    window.proxyStartup.mark('transportError');
    window.proxyStartup.fail();
});

