package io.github.connellite.proxy.security;

import org.springframework.security.web.header.HeaderWriter;
import org.springframework.security.web.header.writers.DelegatingRequestMatcherHeaderWriter;
import org.springframework.security.web.header.writers.frameoptions.XFrameOptionsHeaderWriter;
import org.springframework.security.web.header.writers.frameoptions.XFrameOptionsHeaderWriter.XFrameOptionsMode;
import org.springframework.security.web.util.matcher.NegatedRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.stereotype.Component;
#if SPRING_BOOT_3
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
#else
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
#endif

/**
 * FileUpload posts into a hidden iframe. Those two responses may be framed by this origin.
 * Every other response keeps {@code X-Frame-Options: DENY}.
 */
@Component
public class DecoyFrameOptionsHeaderWriter implements HeaderWriter {

    private final HeaderWriter delegate = new DelegatingRequestMatcherHeaderWriter(
            new NegatedRequestMatcher(uploads()), new XFrameOptionsHeaderWriter(XFrameOptionsMode.DENY));

    @Override
    public void writeHeaders(HttpServletRequest request, HttpServletResponse response) {
        delegate.writeHeaders(request, response);
    }

    private static RequestMatcher uploads() {
#if SPRING_BOOT_3
        return new OrRequestMatcher(
                PathPatternRequestMatcher.withDefaults().matcher("/proxyAdmin/rpc/decoy-upload"),
                PathPatternRequestMatcher.withDefaults().matcher("/proxyAdmin/rpc/decoy-image-upload"),
                PathPatternRequestMatcher.withDefaults().matcher("/proxyAdmin/rpc/decoy-favicon-upload"));
#else
        return new OrRequestMatcher(
                new AntPathRequestMatcher("/proxyAdmin/rpc/decoy-upload"),
                new AntPathRequestMatcher("/proxyAdmin/rpc/decoy-image-upload"),
                new AntPathRequestMatcher("/proxyAdmin/rpc/decoy-favicon-upload"));
#endif
    }
}
