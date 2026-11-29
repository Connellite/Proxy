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
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;

import java.io.IOException;

/**
 * Clears the admin-UI failure counter after a successful form login, then opens the admin UI.
 */
public class AdminUiLoginSuccessHandler extends SimpleUrlAuthenticationSuccessHandler {

    private final AdminUiLockoutService lockout;

    public AdminUiLoginSuccessHandler(AdminUiLockoutService lockout) {
        this.lockout = lockout;
        setDefaultTargetUrl("/admin.html");
        setAlwaysUseDefaultTargetUrl(true);
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException, ServletException {
        lockout.recordSuccess(authentication.getName());
        super.onAuthenticationSuccess(request, response, authentication);
    }
}
