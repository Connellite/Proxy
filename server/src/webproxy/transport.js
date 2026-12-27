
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
        tag.src = src;
        await new Promise((resolve,reject) => {
            tag.onload = resolve;
            tag.onerror = reject;
            child.document.head.appendChild(tag);
        });
    }

    const config = await fetch('/config',{cache:'no-store'});
    if (!config.ok) throw Error('Web Proxy configuration unavailable');
    const pem = await config.text();
    if (pem) {
        await script('/client.js');
        child.install(pem, 'wss://' + location.host + '/wisp/');
    }
    await script('/vendor/transports/libcurl.js');
    // The controller discovers transferable streams using the shell realm's instanceof.
    // Keep the body streaming and forward cancellation to libcurl.
    window.LibcurlTransport = {
        LibcurlClient: class extends child.LibcurlTransport.LibcurlClient {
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

