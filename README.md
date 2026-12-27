# Proxy (JAR + WAR + Native, Spring Boot 2 / 4)

HTTP / HTTPS / SOCKS4 / SOCKS5 proxy with SQLite accounts and admin web UI.


## Modules

| Module | Artifact | Role |
|--------|----------|------|
| `rpc` | `proxy-rpc` | Shared GWT-RPC DTOs / API |
| `client` | `proxy-client` | GWT admin UI |
| `server` | `proxy` | Spring Boot proxy + admin |

Build from the repository root (reactor). Profiles live on the parent POM.

## Build profiles

Both JVM profiles target Java 17 and produce an executable JAR and a WAR in `server/target/`.

| Maven profile | Spring Boot | Manifold symbol | Runtime |
|---|---|---|---|
| `spring-2` (default) | 2.7 | `SPRING_BOOT_2` | Java 17, Tomcat 9 for WAR |
| `spring-4` | 4.2 | `SPRING_BOOT_4` | Java 17+, Tomcat 11 (Servlet 6.1) for WAR |
| `native` | 4.2 | `SPRING_BOOT_4` | GraalVM 25.0.2+ with `native-image` for compilation |

```bash
mvn -Pspring-2 clean package
mvn -Pspring-4 clean package
mvn -Pnative clean package
```

Native prerequisites: GraalVM / Liberica NIK with `native-image`. On Windows use **x64 Native Tools Command Prompt** (Visual Studio Build Tools).

## Run (embedded)

```bash
java -jar server/target/proxy-*.jar
```

- Admin UI: http://localhost:8080/ (`admin` / `admin`)
- HTTP `:3128` · HTTPS TLS-to-proxy `:3129` (off by default) · SOCKS4/5 `:1080`

For WAR deployments in external Tomcat, add `--add-opens=java.base/sun.nio.ch=ALL-UNNAMED` to the Tomcat JVM options.

## Protocols / ZeroOmega


| Profile | Protocol | Port | Notes |
|---------|----------|------|--------|
| HTTP | HTTP | 3128 | HTTPS websites via `CONNECT` |
| HTTPS | HTTPS | 3129 | TLS to proxy; enable in Settings (self-signed) |
| SOCKS5 | SOCKS5 | 1080 | user/password when auth on |
| SOCKS4 | SOCKS4 | 1080 | only when SOCKS auth is **off** |

## SSH bridge

A station behind NAT dials the relay on the static host. On one station, save the other station's code. That station listens on the local host and port from its Connection tab (default `127.0.0.1:2222`). The other station dials the sshd host and port from its own Connection tab (default `127.0.0.1:22`). The relay only introduces them.

1. On the Tomcat admin, open Tunnel → Relay. Turn the relay on (`0.0.0.0:7000`). Add a token (and a description) and copy it, and copy the certificate fingerprint. Add a network if the relay should not accept every address.
2. On each native build, open Tunnel → Connection. The station code is already there. Enter the relay address, token and fingerprint, and the local address and sshd address. Turn the connection on.
3. On the station you ssh from, add the other station's code. Turn on "When both are online", or press Connect.
4. `ssh -p <local port> user@<local host>`

## Active connections

Open inbound client TCP channels after accept (not “users”). Released on channel close; reset on listener restart. See docs.
