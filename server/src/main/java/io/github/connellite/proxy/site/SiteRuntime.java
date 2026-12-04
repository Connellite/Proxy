package io.github.connellite.proxy.site;

import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.service.SettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** Starts the site listener from the saved settings. A bind failure stays here. */
@Slf4j
@Component
@RequiredArgsConstructor
public class SiteRuntime {

    private final SiteCatalog catalog;
    private final SiteServer siteServer;
    private final SettingsService settingsService;

    public void restart() {
        catalog.reload();
        siteServer.stop();
        AppSettings settings = settingsService.get();
        if (!settings.isSiteEnabled()) {
            log.info("HTTPS sites disabled");
            return;
        }
        try {
            siteServer.start(settings.getSiteBindHost(), settings.getSitePort());
        } catch (Exception ex) {
            String text = ex.getMessage();
            if (text == null || text.isBlank()) {
                text = ex.getClass().getSimpleName();
            }
            throw new IllegalStateException("HTTPS sites: " + text, ex);
        }
    }

    public void stop() {
        siteServer.stop();
    }

    public boolean isRunning() {
        return siteServer.isRunning();
    }
}
