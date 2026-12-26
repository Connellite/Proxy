import {makeTLSClient, setCryptoImplementation, loadX509FromPem} from '@reclaimprotocol/tls';
import {webcryptoCrypto} from '@reclaimprotocol/tls/webcrypto';
setCryptoImplementation(webcryptoCrypto);
const NativeSocket = globalThis.WebSocket;
const append = (a,b) => {
    const result = new Uint8Array(a.length+b.length);
    result.set(a);
    result.set(b,a.length);
    return result;
};

// Only the libcurl iframe gets this constructor. The top-level page retains its native WebSocket.
globalThis.install = (pem, endpoint) => {
    globalThis.WebSocket = class extends EventTarget {
        constructor(url) {
            super();
            for (const name of ['message','error','close','open']) {
                this.addEventListener(name, event => this['on'+name]?.(event));
            }
            if (String(url) !== endpoint) throw Error('unexpected URL '+url);
            const wire = new NativeSocket(url);
            wire.binaryType = 'arraybuffer';
            let pending = new Uint8Array();
            let reads = Promise.resolve();
            let writes = Promise.resolve();
            const fail = err => {
                console.error(String(err));
                wire.close();
            };
            const tls = makeTLSClient({
                host:new URL(endpoint).hostname, verifyServerCertificate:true, rootCAs:[loadX509FromPem(pem)],
                supportedProtocolVersions:['TLS1_3'], namedCurves:['SECP256R1'],
                write:async ({header,content}) => wire.send(append(header,content)),
                onHandshake:() => this.dispatchEvent(new Event('open')),
                onTlsEnd:err => { if(err) fail(err); },
                onApplicationData:bytes => {
                    pending = append(pending,bytes);
                    while (pending.length >= 4) {
                        const length = new DataView(pending.buffer).getUint32(0);
                        if (length > 1048572) throw Error('oversize fixture');
                        if (pending.length < length+4) break;
                        const data = pending.slice(4,4+length).buffer;
                        pending = pending.slice(4+length);
                        this.dispatchEvent(new MessageEvent('message',{data}));
                    }
                }
            });
            wire.onopen = () => tls.startHandshake().catch(fail);
            wire.onmessage = e => {
                reads = reads.then(()=>tls.handleReceivedBytes(new Uint8Array(e.data))).catch(fail);
            };
            wire.onclose = () => this.dispatchEvent(new CloseEvent('close'));
            wire.onerror = () => this.dispatchEvent(new Event('error'));
            this.close = () => wire.close();
            this.send = data => {
                const bytes = new Uint8Array(data);
                const prefix = new Uint8Array(4);
                new DataView(prefix.buffer).setUint32(0,bytes.length);
                // Serialize writes and keep application records within the TLS fragment limit.
                writes = writes.then(async () => {
                    const packet = append(prefix, bytes);
                    for (let i=0; i<packet.length; i+=16384) await tls.write(packet.subarray(i,i+16384));
                }).catch(fail);
            };
        }
    };
};


