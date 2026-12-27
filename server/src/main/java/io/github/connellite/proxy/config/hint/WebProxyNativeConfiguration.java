package io.github.connellite.proxy.config.hint;

#if SPRING_BOOT_4
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.ImportRuntimeHints;

@Configuration(proxyBeanMethods = false)
@ImportRuntimeHints(WebProxyNativeConfiguration.Hints.class)
public class WebProxyNativeConfiguration {

    static final class Hints implements RuntimeHintsRegistrar {
        @Override
        public void registerHints(RuntimeHints hints, ClassLoader classLoader) {
            // The listener can be enabled after image creation. Only the server bundle runs in GraalJS.
            hints.resources()
                    .registerPattern("static/webproxy/login.html")
                    .registerPattern("static/proxyLogin/proxyLogin.nocache.js")
                    .registerPattern("static/css/base.css")
                    .registerPattern("static/css/login.css")
                    .registerPattern("webproxy/versions.properties")
                    .registerPattern("webproxy/www.list")
                    .registerPattern("webproxy/www/**")
                    .registerPattern("webproxy/wisp/server.js")
                    .registerPattern("webproxy/scramjet/package/dist/scramjet.js")
                    .registerPattern("webproxy/scramjet/package/dist/scramjet.wasm");
        }
    }
}
#else
public final class WebProxyNativeConfiguration {
    private WebProxyNativeConfiguration() {
    }
}
#endif
