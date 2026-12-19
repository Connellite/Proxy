package io.github.connellite.proxy.gwt.upstream;

import io.github.connellite.proxy.client.rpc.AdminRpcException;
import io.github.connellite.proxy.client.rpc.dto.OutboundSettingsGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UpstreamProxiesPageGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UpstreamProxyFormGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UpstreamProxyRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UpstreamProxyTypeGWT;
import io.github.connellite.proxy.client.rpc.upstream.UpstreamService;
import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.gwt.AdminRpcSupport;
import io.github.connellite.proxy.gwt.GwtRemoteServiceServlet;
import io.github.connellite.proxy.mapper.AdminRpcManualMapper;
import io.github.connellite.proxy.mapper.UpstreamProxyFormMapper;
import io.github.connellite.proxy.model.UpstreamProxy;
import io.github.connellite.proxy.model.UpstreamProxyType;
import io.github.connellite.proxy.proxy.outbound.settings.OutboundInterfaces;
import io.github.connellite.proxy.service.SettingsService;
import io.github.connellite.proxy.service.UpstreamProxyService;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.ArrayList;

@Component
@RequiredArgsConstructor
public class UpstreamServiceImpl extends GwtRemoteServiceServlet implements UpstreamService {

    private final UpstreamProxyService upstreamProxyService;
    private final SettingsService settingsService;
    private final UpstreamProxyFormMapper upstreamProxyFormMapper;
    private final AdminRpcManualMapper adminRpcManualMapper;
    private final AdminRpcSupport rpc;

    @Override
    public UpstreamProxiesPageGWTDTO getUpstreamProxies() {
        UpstreamProxiesPageGWTDTO page = new UpstreamProxiesPageGWTDTO();
        page.setProxies(new ArrayList<>());
        for (UpstreamProxy proxy : upstreamProxyService.findAll()) {
            UpstreamProxyRowGWTDTO row = new UpstreamProxyRowGWTDTO();
            row.setId(proxy.getId());
            row.setName(proxy.getName());
            row.setType(toGwtType(proxy.getType()));
            row.setHost(proxy.getHost());
            row.setPort(proxy.getPort());
            row.setUsername(proxy.getUsername());
            row.setSelected(proxy.isSelected());
            row.setAuthEnabled(proxy.hasAuth());
            page.getProxies().add(row);
            if (proxy.isSelected()) {
                page.setSelectedId(proxy.getId());
            }
        }
        OutboundSettingsGWTDTO outbound = adminRpcManualMapper.toOutboundGWTDTO(settingsService.get());
        OutboundInterfaces.fill(outbound);
        page.setOutbound(outbound);
        return page;
    }

    @Override
    public void saveOutboundSettings(OutboundSettingsGWTDTO form) throws AdminRpcException {
        try {
            AppSettings settings = settingsService.get();
            adminRpcManualMapper.applyOutbound(settings, form);
            settingsService.save(settings);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to save outbound settings", ex);
        }
    }

    @Override
    public UpstreamProxyFormGWTDTO getUpstreamProxyForm(Long id) {
        UpstreamProxyFormGWTDTO form = new UpstreamProxyFormGWTDTO();
        if (id == null) {
            form.setCreating(true);
            form.setType(UpstreamProxyTypeGWT.HTTP);
            form.setPort(UpstreamProxyTypeGWT.HTTP.defaultPort());
            return form;
        }
        UpstreamProxy proxy = upstreamProxyService.getRequired(id);
        form.setCreating(false);
        form.setId(proxy.getId());
        form.setName(proxy.getName());
        form.setType(toGwtType(proxy.getType()));
        form.setHost(proxy.getHost());
        form.setPort(proxy.getPort());
        form.setUsername(proxy.getUsername());
        form.setPasswordSaved(StringUtils.isNotBlank(proxy.getPassword()));
        return form;
    }

    @Override
    public void createUpstreamProxy(UpstreamProxyFormGWTDTO form) throws AdminRpcException {
        try {
            upstreamProxyService.create(upstreamProxyFormMapper.toForm(form, true));
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to create upstream proxy", ex);
        }
    }

    @Override
    public void updateUpstreamProxy(UpstreamProxyFormGWTDTO form) throws AdminRpcException {
        if (form.getId() == null) {
            throw new AdminRpcException("Upstream proxy id is required");
        }
        try {
            upstreamProxyService.update(form.getId(), upstreamProxyFormMapper.toForm(form, false));
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to update upstream proxy", ex);
        }
    }

    @Override
    public void deleteUpstreamProxy(long id) {
        upstreamProxyService.delete(id);
    }

    @Override
    public void selectUpstreamProxy(long id) throws AdminRpcException {
        try {
            upstreamProxyService.select(id);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to select upstream proxy", ex);
        }
    }

    @Override
    public void clearUpstreamProxySelection() {
        upstreamProxyService.clearSelection();
    }

    private static UpstreamProxyTypeGWT toGwtType(UpstreamProxyType type) {
        if (type == null) {
            return UpstreamProxyTypeGWT.HTTP;
        }
        return UpstreamProxyTypeGWT.valueOf(type.name());
    }
}
