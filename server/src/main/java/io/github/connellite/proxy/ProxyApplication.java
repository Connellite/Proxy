package io.github.connellite.proxy;

import io.github.connellite.proxy.util.RuntimeEnvironment;
import io.github.connellite.proxy.util.WindowsConsoleUtf8;
import org.graalvm.nativeimage.Platform;
import org.springframework.boot.Banner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.support.SpringBootServletInitializer;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableAsync
@EnableScheduling
public class ProxyApplication extends SpringBootServletInitializer {

    @Override
    protected SpringApplicationBuilder configure(SpringApplicationBuilder builder) {
        return builder.sources(ProxyApplication.class).bannerMode(Banner.Mode.OFF);
    }

    public static void main(String[] args) {
        if (RuntimeEnvironment.isWindows()) {
            // Required for SystemTray / Desktop.browse on desktop Windows sessions.
            System.setProperty("java.awt.headless", "false");
        }
        // isNativeImage() is first: on a JVM the property is unset, so Platform is never loaded.
        // Platform.includedIn is replaced with a constant at image build time, so on Linux this call
        // is unreachable and WindowsConsoleUtf8 (@Platforms(WINDOWS), kernel32) is dropped.
        // A runtime isWindows() check does not do that: the class stays reachable and the Linux image fails to link.
        if (RuntimeEnvironment.isNativeImage() && Platform.includedIn(Platform.WINDOWS.class)) {
            WindowsConsoleUtf8.enable();
            System.setProperty("logging.charset.console", "UTF-8");
        }
        SpringApplication app = new SpringApplication(ProxyApplication.class);
        app.setBannerMode(Banner.Mode.OFF);
        app.run(args);
    }
}
