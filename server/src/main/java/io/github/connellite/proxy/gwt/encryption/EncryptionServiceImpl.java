package io.github.connellite.proxy.gwt.encryption;

import io.github.connellite.proxy.client.rpc.AdminRpcException;
import io.github.connellite.proxy.client.rpc.dto.EncryptionGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.TlsStatusGWTDTO;
import io.github.connellite.proxy.client.rpc.encryption.EncryptionService;
import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.gwt.AdminRpcSupport;
import io.github.connellite.proxy.gwt.GwtRemoteServiceServlet;
import io.github.connellite.proxy.mapper.AdminRpcManualMapper;
import io.github.connellite.proxy.mapper.AppSettingsMapper;
import io.github.connellite.proxy.mapper.TlsStatusMapper;
import io.github.connellite.proxy.proxy.ProxyServerManager;
import io.github.connellite.proxy.service.SettingsService;
import io.github.connellite.proxy.tls.AcmeCertificateService;
import io.github.connellite.proxy.tls.SelfSignedCertificateService;
import io.github.connellite.proxy.tls.TlsService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
@RequiredArgsConstructor
public class EncryptionServiceImpl extends GwtRemoteServiceServlet implements EncryptionService {

    private final SettingsService settingsService;
    private final ProxyServerManager proxyServerManager;
    private final TlsService tlsService;
    private final AcmeCertificateService acmeCertificateService;
    private final SelfSignedCertificateService selfSignedCertificateService;
    private final AppSettingsMapper appSettingsMapper;
    private final TlsStatusMapper tlsStatusMapper;
    private final AdminRpcManualMapper adminRpcManualMapper;
    private final AdminRpcSupport rpc;

    @Override
    public EncryptionGWTDTO getEncryption() {
        AppSettings settings = settingsService.get();
        EncryptionGWTDTO dto = adminRpcManualMapper.toEncryptionGWTDTO(settings);
        dto.setAcmeOrdering(acmeCertificateService.isOrdering());
        dto.setTlsStatus(tlsStatusMapper.toDto(tlsService.status(settings), rpc.zoneId()));
        return dto;
    }

    @Override
    public TlsStatusGWTDTO previewEncryption(EncryptionGWTDTO form) throws AdminRpcException {
        try {
            AppSettings preview = appSettingsMapper.copy(settingsService.get());
            adminRpcManualMapper.applyEncryption(preview, form);
            return tlsStatusMapper.toDto(tlsService.status(preview), rpc.zoneId());
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to preview encryption", ex);
        }
    }

    @Override
    public void saveEncryption(EncryptionGWTDTO form) throws AdminRpcException {
        try {
            AppSettings settings = settingsService.get();
            adminRpcManualMapper.applyEncryption(settings, form);
            tlsService.validateSettingsOrThrow(settings);
            if (settings.isSelfSignedEnabled()) {
                selfSignedCertificateService.ensureServer(settings);
            }
            settingsService.save(settings);
            proxyServerManager.restart();
            if (settings.isAcmeEnabled()) {
                acmeCertificateService.orderInBackground();
            }
        } catch (Exception ex) {
            throw rpc.toRpcException("Failed to save encryption settings", ex);
        }
    }

    @Override
    public void resetAcmeAccount() throws AdminRpcException {
        try {
            acmeCertificateService.resetAccount();
            if (settingsService.get().isAcmeEnabled()) {
                acmeCertificateService.orderInBackground();
            }
        } catch (IOException | RuntimeException ex) {
            throw rpc.toRpcException("Failed to reset ACME account", ex);
        }
    }
}
