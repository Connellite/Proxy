import {ConnectorSocket} from '../main/resources/webproxy/wisp/connector.mjs';
import {server} from '@mercuryworkshop/wisp-js/server';

server.options.allow_udp_streams = false;
server.options.stream_limit_total = 128;
const ws = {
    OPEN:1, readyState:1, bufferedAmount:0,
    send(bytes) { emit(bytes); },
    close() { this.readyState = 3; }
};
const conn = new server.ServerConnection(ws, '/wisp/', {
    TCPSocket:ConnectorSocket, wisp_version:1
});
globalThis.receive = bytes => ws.onmessage({data:bytes});
globalThis.finish = () => ws.onclose();
globalThis.count = () => Object.keys(conn.streams).length;
conn.setup().then(() => conn.run()).catch(e => { globalThis.failure = String(e.stack || e); });
