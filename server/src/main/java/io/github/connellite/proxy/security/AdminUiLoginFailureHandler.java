package io.github.connellite.proxy.security;

#if SPRING_BOOT_3
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
#else
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
#endif
import io.github.connellite.proxy.service.AdminUiLockoutService;
import org.springframework.security.authentication.AccountExpiredException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationFailureHandler;

import java.io.IOException;

/**
 * Counts a wrong admin-UI password and sends a locked account to {@code /login?locked}.
 */
public class AdminUiLoginFailureHandler extends SimpleUrlAuthenticationFailureHandler {

    private final AdminUiLockoutService lockout;

    public AdminUiLoginFailureHandler(AdminUiLockoutService lockout) {
        this.lockout = lockout;
        setDefaultFailureUrl("/login?error");
    }

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
                                        AuthenticationException exception) throws IOException, ServletException {
        String username = request.getParameter("username");
        if (exception instanceof LockedException) {
            lockout.logLocked(username);
            getRedirectStrategy().sendRedirect(request, response, "/login?locked");
            return;
        }
        if (exception instanceof AccountExpiredException) {
            lockout.logExpired(username);
            super.onAuthenticationFailure(request, response, exception);
            return;
        }
        if (exception instanceof BadCredentialsException && lockout.recordFailure(username)) {
            getRedirectStrategy().sendRedirect(request, response, "/login?locked");
            return;
        }
        super.onAuthenticationFailure(request, response, exception);
    }
}
