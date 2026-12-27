package io.github.connellite.proxy.webproxy;

import io.github.connellite.proxy.config.ProxyProperties;
import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.mapper.AdminRpcManualMapper;
import io.github.connellite.proxy.mapper.AppSettingsMapperImpl;
import io.github.connellite.proxy.model.ConfigEntry;
import io.github.connellite.proxy.proxy.ProxyServerManager;
import io.github.connellite.proxy.repository.ConfigRepository;
import io.github.connellite.proxy.service.SettingsService;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WebProxySettingsTest {
    @Test
    void settingsRoundTripAndWriteOnlyKey() {
        var repo = mock(ConfigRepository.class);
        List<ConfigEntry> entries = new ArrayList<>();
        when(repo.findAll()).thenReturn(entries);
        when(repo.saveAll(anyList())).thenAnswer(call -> {
            List<ConfigEntry> saved = call.getArgument(0);
            entries.addAll(saved);
            return saved;
        });
        var mapper = new AppSettingsMapperImpl();
        var service = new SettingsService(repo, new ProxyProperties(), mapper, null);
        var settings = new AppSettings();
        assertFalse(settings.isWebProxyEnabled());
        assertEquals("0.0.0.0", settings.getWebProxyBindHost());
        assertFalse(settings.isWebProxyWispTlsEnabled());
        settings.setWebProxyEnabled(true);
        settings.setWebProxyHttpTestMode(true);
        settings.setWebProxyWispTlsEnabled(true);
        settings.setWebProxyServerName("web.example.org");
        settings.setWebProxyBindHost("127.0.0.1");
        settings.setWebProxyPort(9443);
        settings.setWebProxyCustomCertificate(true);
        settings.setWebProxyCertificateChain("cert");
        settings.setWebProxyPrivateKey("secret");
        TransactionSynchronizationManager.initSynchronization();
        try {
            service.save(settings);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
        var loaded = service.get();
        var form = new AdminRpcManualMapper(mock(ProxyServerManager.class)).toSettingsGWTDTO(loaded);
        assertTrue(form.isWebProxyEnabled());
        assertTrue(form.isWebProxyHttpTestMode());
        form.setWebProxyHttpTestMode(false);
        assertTrue(form.isWebProxyWispTlsEnabled());
        assertEquals(9443, form.getWebProxyPort());
        assertEquals("web.example.org", form.getWebProxyServerName());
        assertEquals("127.0.0.1", form.getWebProxyBindHost());
        assertTrue(form.isWebProxyCustomCertificate());
        assertEquals("cert", form.getWebProxyCertificateChain());
        assertTrue(form.isWebProxyKeySaved());
        assertNull(form.getWebProxyPrivateKey());
        form.setWebProxyPrivateKey("");
        form.setWebProxyPort(8443);
        mapper.apply(loaded, form);
        assertEquals("secret", loaded.getWebProxyPrivateKey());
        assertEquals(8443, loaded.getWebProxyPort());
        assertThrows(IllegalArgumentException.class, () -> WebProxyTls.create(loaded));
    }

    @Test
    void rejectLocalDestinations() {
        for (String host : List.of("127.0.0.1", "::1", "169.254.169.254", "10.1.1.1", "fd00::1")) {
            assertThrows(IllegalArgumentException.class, () -> WispSession.publicAddress(host));
        }
    }
}
