package io.github.connellite.proxy.gwt;

#if SPRING_BOOT_3
import com.google.gwt.user.server.rpc.jakarta.RemoteServiceServlet;
import jakarta.servlet.http.HttpServletRequest;
#else
import com.google.gwt.user.server.rpc.RemoteServiceServlet;
import javax.servlet.http.HttpServletRequest;
#endif

import com.google.gwt.user.server.rpc.SerializationPolicy;
import com.google.gwt.user.server.rpc.SerializationPolicyLoader;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.io.InputStream;
import java.text.ParseException;

@Slf4j
public abstract class GwtRemoteServiceServlet extends RemoteServiceServlet {

    /**
     * Spring Boot serves {@code *.gwt.rpc} from the classpath ({@code static/proxyAdmin/}),
     * not via {@code ServletContext#getResource}, so load the policy explicitly.
     */
    @Override
    protected SerializationPolicy doGetSerializationPolicy(HttpServletRequest request,
                                                           String moduleBaseURL,
                                                           String strongName) {
        String resourcePath = "static/proxyAdmin/" + strongName + ".gwt.rpc";
        try (InputStream stream = Thread.currentThread().getContextClassLoader().getResourceAsStream(resourcePath)) {
            if (stream != null) {
                return SerializationPolicyLoader.loadFromStream(stream, null);
            }
        } catch (IOException | ParseException ex) {
            log.warn("Failed to load GWT serialization policy {}", resourcePath, ex);
        }
        SerializationPolicy fallback = super.doGetSerializationPolicy(request, moduleBaseURL, strongName);
        if (fallback == null) {
            log.warn("GWT serialization policy not found for strongName={} (looked for classpath:{})",
                    strongName, resourcePath);
        }
        return fallback;
    }
}
