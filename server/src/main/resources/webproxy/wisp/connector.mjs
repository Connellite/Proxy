// Socket contract consumed by wisp-js. GraalJS receives only the per-stream host functions.
export class ConnectorSocket {
    constructor(host, port) {
        this.hostname = host;
        this.port = port;
    }
    connect() {
        return new Promise((resolve, reject) => {
            this.handle = globalThis.dial(this.hostname, this.port, resolve, reject);
        });
    }
    recv() {
        return new Promise((resolve, reject) => this.handle.read(resolve, reject));
    }
    send(data) {
        return new Promise((resolve, reject) => this.handle.write(data, resolve, reject));
    }
    // The adapter requests one Netty read at a time.
    pause() {}
    resume() {}
    close() {
        this.handle?.close();
    }
}
