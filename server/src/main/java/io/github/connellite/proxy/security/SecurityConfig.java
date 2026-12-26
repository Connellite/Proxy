package io.github.connellite.proxy.security;

import io.github.connellite.proxy.directory.AdDirectoryService;
import io.github.connellite.proxy.repository.ProxyUserRepository;
import io.github.connellite.proxy.service.AdminUiLockoutService;
import io.github.connellite.proxy.service.AdminUserDetailsService;
import io.github.connellite.proxy.service.ProxyAuthService;
import io.github.connellite.proxy.service.ProxyGroupService;
import io.github.connellite.proxy.service.SettingsService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
#if SPRING_BOOT_4
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
#else
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
#endif

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private static final String[] PUBLIC_PATHS = {
            "/css/**",
            "/js/**",
            "/icons/**",
            "/login",
            "/proxyLogin/proxyLogin.nocache.js"
    };

    private final AdminUserDetailsService adminUserDetailsService;
    private final AdminUiLockoutService adminUiLockoutService;
    private final DecoyFrameOptionsHeaderWriter decoyFrameOptions;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   SettingsService settingsService,
                                                   ProxyUserRepository userRepository,
                                                   AdDirectoryService directoryService,
                                                   ProxyGroupService groupService,
                                                   ProxyAuthService authService) throws Exception {
        // Tried before the local user-details provider; it passes local accounts through untouched.
        http.authenticationProvider(new AdAdminAuthenticationProvider(
                settingsService, userRepository, directoryService, groupService, authService));
#if SPRING_BOOT_4
        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(PUBLIC_PATHS).permitAll()
                        .anyRequest().hasRole("ADMIN"))
                .formLogin(form -> form
                        .loginPage("/login")
                        .successHandler(new AdminUiLoginSuccessHandler(adminUiLockoutService))
                        .failureHandler(new AdminUiLoginFailureHandler(adminUiLockoutService))
                        .permitAll())
                .logout(logout -> logout
                        // GWT uses Window.Location.assign("/logout") → GET
                        .logoutRequestMatcher(PathPatternRequestMatcher.withDefaults().matcher("/logout"))
                        .logoutSuccessUrl("/login?logout")
                        .permitAll())
                // GWT RPC cannot follow a redirect to the login page; the client handles 401 itself
                .exceptionHandling(ex -> ex.defaultAuthenticationEntryPointFor(
                        new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
                        PathPatternRequestMatcher.withDefaults().matcher("/proxyAdmin/rpc/**")))
                .userDetailsService(adminUserDetailsService)
                .csrf(csrf -> csrf.ignoringRequestMatchers("/proxyAdmin/rpc/**"))
                .headers(headers -> headers
                        .frameOptions(frame -> frame.disable())
                        .addHeaderWriter(decoyFrameOptions));
#else
        http
                .authorizeRequests()
                .antMatchers(PUBLIC_PATHS).permitAll()
                .anyRequest().hasRole("ADMIN")
                .and()
                .formLogin()
                .loginPage("/login")
                .successHandler(new AdminUiLoginSuccessHandler(adminUiLockoutService))
                .failureHandler(new AdminUiLoginFailureHandler(adminUiLockoutService))
                .permitAll()
                .and()
                .logout()
                .logoutRequestMatcher(new AntPathRequestMatcher("/logout"))
                .logoutSuccessUrl("/login?logout")
                .permitAll()
                .and()
                // GWT RPC cannot follow a redirect to the login page; the client handles 401 itself
                .exceptionHandling()
                .defaultAuthenticationEntryPointFor(
                        new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
                        new AntPathRequestMatcher("/proxyAdmin/rpc/**"))
                .and()
                .csrf()
                .ignoringAntMatchers("/proxyAdmin/rpc/**")
                .and()
                .headers()
                .frameOptions().disable()
                .addHeaderWriter(decoyFrameOptions)
                .and()
                .userDetailsService(adminUserDetailsService);
#endif
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
