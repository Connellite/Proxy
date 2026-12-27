package io.github.connellite.proxy.mapper;

import io.github.connellite.proxy.client.rpc.dto.ClientHelloSplitModeGWT;
import io.github.connellite.proxy.client.rpc.dto.EncryptionGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.OutboundSettingsGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SettingsGWTDTO;
import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.dto.EncryptionForm;
import io.github.connellite.proxy.proxy.ProxyServerManager;
import io.github.connellite.proxy.proxy.outbound.tls.ClientHelloSplitMode;
import io.github.connellite.proxy.tls.AcmeCertificateService;
import io.github.connellite.proxy.tls.SelfSignedSubject;
import io.github.connellite.proxy.util.LocalBindAddresses;
import io.github.connellite.proxy.webproxy.WebProxyAssets;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.ArrayList;

/**
 * Non-MapStruct mappings that depend on runtime state or have non-trivial field rules.
 */
@Component
@RequiredArgsConstructor
public class AdminRpcManualMapper {

    private final ProxyServerManager proxyServerManager;

    public SettingsGWTDTO toSettingsGWTDTO(AppSettings settings) {
        SettingsGWTDTO dto = new SettingsGWTDTO();
        dto.setHttpEnabled(settings.isHttpEnabled());
        dto.setHttpBindHost(settings.getHttpBindHost());
        dto.setHttpPort(settings.getHttpPort());
        dto.setSocksEnabled(settings.isSocksEnabled());
        dto.setSocksBindHost(settings.getSocksBindHost());
        dto.setSocksPort(settings.getSocksPort());
        dto.setSshEnabled(settings.isSshEnabled());
        dto.setSshBindHost(settings.getSshBindHost());
        dto.setSshPort(settings.getSshPort());
        dto.setWebProxyEnabled(settings.isWebProxyEnabled());
        dto.setWebProxyHttpTestMode(settings.isWebProxyHttpTestMode());
        dto.setWebProxyBindHost(settings.getWebProxyBindHost());
        dto.setWebProxyPort(settings.getWebProxyPort());
        dto.setWebProxyServerName(settings.getWebProxyServerName());
        dto.setWebProxyCustomCertificate(settings.isWebProxyCustomCertificate());
        dto.setWebProxyCertificateChain(settings.getWebProxyCertificateChain());
        dto.setWebProxyKeySaved(StringUtils.isNotBlank(settings.getWebProxyPrivateKey()));
        dto.setWebProxyWispTlsEnabled(settings.isWebProxyWispTlsEnabled());
        dto.setWebProxyRunning(proxyServerManager.isWebProxyRunning());
        try {
            dto.setWebProxyVersions(WebProxyAssets.versions());
        } catch (IOException ex) {
            dto.setWebProxyVersions(ex.getMessage());
        }
        dto.setHttpAuthRequired(settings.isHttpAuthRequired());
        dto.setSocksAuthRequired(settings.isSocksAuthRequired());
        dto.setSocksUdpEnabled(settings.isSocksUdpEnabled());
        dto.setHttpRunning(proxyServerManager.isHttpRunning());
        dto.setHttpsRunning(proxyServerManager.isHttpsRunning());
        dto.setSocksRunning(proxyServerManager.isSocksRunning());
        dto.setSshRunning(proxyServerManager.isSshRunning());
        dto.setLastError(proxyServerManager.getLastError());
        dto.setBindHostOptions(new ArrayList<>(LocalBindAddresses.optionsIncluding(
                settings.getHttpBindHost(), settings.getSocksBindHost(), settings.getSshBindHost(), settings.getWebProxyBindHost())));
        dto.setAdminUiLockoutEnabled(settings.isAdminUiLockoutEnabled());
        dto.setAdminUiLockoutMaxAttempts(settings.getAdminUiLockoutMaxAttempts());
        dto.setAdminUiLockoutMinutes(settings.getAdminUiLockoutMinutes());
        return dto;
    }

    public OutboundSettingsGWTDTO toOutboundGWTDTO(AppSettings settings) {
        OutboundSettingsGWTDTO dto = new OutboundSettingsGWTDTO();
        dto.setOutboundTtl(settings.getOutboundTtl());
        dto.setOutboundInterface(StringUtils.trimToEmpty(settings.getOutboundInterface()));
        dto.setOutboundInterfaceDns(settings.isOutboundInterfaceDns());
        dto.setOutboundInterfaceDnsServer(StringUtils.defaultIfBlank(settings.getOutboundInterfaceDnsServer(), "1.1.1.1"));
        dto.setClientHelloSplitTunnelEnabled(settings.isClientHelloSplitTunnelEnabled());
        dto.setClientHelloSplitTunnelMode(ClientHelloSplitModeGWT.fromWire(settings.getClientHelloSplitTunnelMode()));
        dto.setClientHelloSplitTunnelPosition(settings.getClientHelloSplitTunnelPosition());
        dto.setClientHelloSplitUpstreamEnabled(settings.isClientHelloSplitUpstreamEnabled());
        dto.setClientHelloSplitUpstreamMode(ClientHelloSplitModeGWT.fromWire(settings.getClientHelloSplitUpstreamMode()));
        dto.setClientHelloSplitUpstreamPosition(settings.getClientHelloSplitUpstreamPosition());
        dto.setHttpHeaderMangleEnabled(settings.isHttpHeaderMangleEnabled());
        return dto;
    }

    public void applyOutbound(AppSettings settings, OutboundSettingsGWTDTO form) {
        settings.setOutboundTtl(form.getOutboundTtl());
        settings.setOutboundInterface(StringUtils.trimToEmpty(form.getOutboundInterface()));
        settings.setOutboundInterfaceDns(form.isOutboundInterfaceDns());
        settings.setOutboundInterfaceDnsServer(StringUtils.trimToEmpty(form.getOutboundInterfaceDnsServer()));
        settings.setClientHelloSplitTunnelEnabled(form.isClientHelloSplitTunnelEnabled());
        ClientHelloSplitModeGWT tunnelMode = form.getClientHelloSplitTunnelMode();
        settings.setClientHelloSplitTunnelMode(ClientHelloSplitMode.fromWire(tunnelMode == null ? null : tunnelMode.name()).name());
        settings.setClientHelloSplitTunnelPosition(form.getClientHelloSplitTunnelPosition());
        settings.setClientHelloSplitUpstreamEnabled(form.isClientHelloSplitUpstreamEnabled());
        ClientHelloSplitModeGWT upstreamMode = form.getClientHelloSplitUpstreamMode();
        settings.setClientHelloSplitUpstreamMode(ClientHelloSplitMode.fromWire(upstreamMode == null ? null : upstreamMode.name()).name());
        settings.setClientHelloSplitUpstreamPosition(form.getClientHelloSplitUpstreamPosition());
        settings.setHttpHeaderMangleEnabled(form.isHttpHeaderMangleEnabled());
    }

    public EncryptionGWTDTO toEncryptionGWTDTO(AppSettings settings) {
        EncryptionGWTDTO dto = new EncryptionGWTDTO();
        dto.setHttpsEnabled(settings.isHttpsEnabled());
        dto.setHttpsAuthRequired(settings.isHttpsAuthRequired());
        dto.setHttpsBindHost(settings.getHttpsBindHost());
        dto.setHttpsPort(settings.getHttpsPort());
        dto.setServerName(settings.getHttpsServerName() != null ? settings.getHttpsServerName() : "");
        dto.setCertificateChain(settings.getHttpsCertificateChain());
        dto.setCertificatePath(settings.getHttpsCertificatePath());
        dto.setPrivateKey(null);
        dto.setPrivateKeyPath(settings.getHttpsPrivateKeyPath());
        dto.setPrivateKeySaved(StringUtils.isNotBlank(settings.getHttpsPrivateKey()));
        dto.setHttpsRunning(proxyServerManager.isHttpsRunning());
        dto.setLastError(proxyServerManager.getLastError());
        dto.setBindHostOptions(new ArrayList<>(LocalBindAddresses.optionsIncluding(
                settings.getHttpsBindHost(), settings.getAcmeHttpBindHost())));
        dto.setAcmeEnabled(settings.isAcmeEnabled());
        dto.setAcmeContactEmail(settings.getAcmeContactEmail() != null ? settings.getAcmeContactEmail() : "");
        dto.setAcmeDirectoryUrl(settings.getAcmeDirectoryUrl() != null ? settings.getAcmeDirectoryUrl() : "");
        dto.setAcmeTermsAccepted(settings.isAcmeTermsAccepted());
        dto.setAcmeHttpBindHost(settings.getAcmeHttpBindHost());
        dto.setAcmeRenewWithinDays(settings.getAcmeRenewWithinDays());
        dto.setSelfSignedEnabled(settings.isSelfSignedEnabled());
        dto.setSubjectCountry(settings.getSelfSignedCountry());
        dto.setSubjectState(settings.getSelfSignedState());
        dto.setSubjectLocality(settings.getSelfSignedLocality());
        dto.setSubjectOrganization(settings.getSelfSignedOrganization());
        dto.setSubjectUnit(settings.getSelfSignedUnit());
        dto.setSubjectEmail(settings.getSelfSignedEmail());
        return dto;
    }

    public void applyEncryption(AppSettings settings, EncryptionGWTDTO form) {
        EncryptionForm bridge = new EncryptionForm();
        bridge.setHttpsEnabled(form.isHttpsEnabled());
        bridge.setHttpsAuthRequired(form.isHttpsAuthRequired());
        bridge.setHttpsBindHost(form.getHttpsBindHost());
        bridge.setHttpsPort(form.getHttpsPort());
        bridge.setServerName(form.getServerName());
        bridge.setCertificateChain(form.getCertificateChain());
        bridge.setCertificatePath(form.getCertificatePath());
        bridge.setPrivateKey(form.getPrivateKey());
        bridge.setPrivateKeyPath(form.getPrivateKeyPath());
        bridge.setPrivateKeySaved(form.isPrivateKeySaved());

        settings.setHttpsEnabled(bridge.isHttpsEnabled());
        settings.setHttpsAuthRequired(bridge.isHttpsAuthRequired());
        settings.setHttpsBindHost(bridge.getHttpsBindHost().trim());
        settings.setHttpsPort(bridge.getHttpsPort());
        settings.setHttpsServerName(StringUtils.trimToNull(bridge.getServerName()));
        applyAcmeFields(settings, form);
        settings.setSelfSignedEnabled(form.isSelfSignedEnabled());
        if (form.isSelfSignedEnabled()) {
            SelfSignedSubject subject = SelfSignedSubject.of(form.getSubjectCountry(), form.getSubjectState(),
                    form.getSubjectLocality(), form.getSubjectOrganization(), form.getSubjectUnit(), form.getSubjectEmail());
            settings.setSelfSignedCountry(subject.country());
            settings.setSelfSignedState(subject.state());
            settings.setSelfSignedLocality(subject.locality());
            settings.setSelfSignedOrganization(subject.organization());
            settings.setSelfSignedUnit(subject.unit());
            settings.setSelfSignedEmail(subject.email());
        }
        if (!settings.isAcmeEnabled() && !settings.isSelfSignedEnabled()) {
            applyCertificateFields(settings, bridge);
            applyPrivateKeyFields(settings, bridge);
        }
    }

    private static void applyAcmeFields(AppSettings settings, EncryptionGWTDTO form) {
        String previousDirectory = AcmeCertificateService.directoryKey(settings.getAcmeDirectoryUrl());
        String nextDirectory = AcmeCertificateService.directoryKey(form.getAcmeDirectoryUrl());
        settings.setAcmeEnabled(form.isAcmeEnabled() && !form.isSelfSignedEnabled());
        settings.setAcmeContactEmail(StringUtils.trimToNull(form.getAcmeContactEmail()));
        settings.setAcmeDirectoryUrl(StringUtils.trimToNull(form.getAcmeDirectoryUrl()));
        if (!previousDirectory.equals(nextDirectory)) {
            settings.setAcmeAccountUrl(null);
        }
        settings.setAcmeTermsAccepted(form.isAcmeTermsAccepted());
        String bindHost = StringUtils.trimToNull(form.getAcmeHttpBindHost());
        settings.setAcmeHttpBindHost(bindHost != null ? bindHost : "0.0.0.0");
        settings.setAcmeRenewWithinDays(form.getAcmeRenewWithinDays());
    }

    private static void applyCertificateFields(AppSettings settings, EncryptionForm form) {
        String chain = StringUtils.trimToNull(form.getCertificateChain());
        String path = StringUtils.trimToNull(form.getCertificatePath());
        if (chain != null && path != null) {
            throw new IllegalArgumentException("certificate data and file can't be set together");
        }
        if (path != null) {
            settings.setHttpsCertificatePath(path);
            settings.setHttpsCertificateChain(null);
        } else {
            settings.setHttpsCertificatePath(null);
            settings.setHttpsCertificateChain(chain);
        }
    }

    private static void applyPrivateKeyFields(AppSettings settings, EncryptionForm form) {
        String key = form.getPrivateKey();
        boolean keyProvided = StringUtils.isNotBlank(key);
        String path = StringUtils.trimToNull(form.getPrivateKeyPath());
        if (keyProvided && path != null) {
            throw new IllegalArgumentException("private key data and file can't be set together");
        }
        if (path != null) {
            settings.setHttpsPrivateKeyPath(path);
            settings.setHttpsPrivateKey(null);
        } else if (keyProvided) {
            settings.setHttpsPrivateKey(key.trim());
            settings.setHttpsPrivateKeyPath(null);
        } else if (form.isPrivateKeySaved()) {
            settings.setHttpsPrivateKeyPath(null);
        } else {
            settings.setHttpsPrivateKey(null);
            settings.setHttpsPrivateKeyPath(null);
        }
    }
}
