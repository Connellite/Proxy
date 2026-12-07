package io.github.connellite.proxy.gwt.decoy;

import io.github.connellite.proxy.client.rpc.AdminRpcException;
import io.github.connellite.proxy.client.rpc.decoy.DecoyService;
import io.github.connellite.proxy.client.rpc.dto.DecoyFileGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.DecoyPageGWTDTO;
import io.github.connellite.proxy.decoy.DecoyCatalog;
import io.github.connellite.proxy.decoy.DecoyFiles;
import io.github.connellite.proxy.decoy.StoredFavicon;
import io.github.connellite.proxy.decoy.StoredPage;
import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.gwt.AdminRpcSupport;
import io.github.connellite.proxy.gwt.GwtRemoteServiceServlet;
import io.github.connellite.proxy.service.SettingsService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

@Component
@RequiredArgsConstructor
public class DecoyServiceImpl extends GwtRemoteServiceServlet implements DecoyService {

    private final DecoyCatalog catalog;
    private final DecoyFiles files;
    private final SettingsService settingsService;
    private final AdminRpcSupport rpc;

    @Override
    public DecoyPageGWTDTO getDecoy() throws AdminRpcException {
        try {
            return page();
        } catch (IOException ex) {
            throw rpc.toRpcException("Failed to read the decoy site", ex);
        }
    }

    @Override
    public void saveDecoy(boolean enabled, String title) throws AdminRpcException {
        try {
            catalog.saveSettings(enabled, title);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to save the decoy site", ex);
        }
    }

    @Override
    public void deleteDecoyImage(String name) throws AdminRpcException {
        try {
            catalog.deleteImage(name);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to delete the image", ex);
        }
    }

    @Override
    public void deleteDecoyPage(String name) throws AdminRpcException {
        try {
            catalog.deletePage(name);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to delete the decoy page", ex);
        }
    }

    @Override
    public void deleteDecoyFavicon() throws AdminRpcException {
        try {
            catalog.deleteFavicon();
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to delete the favicon", ex);
        }
    }

    private DecoyPageGWTDTO page() throws IOException {
        AppSettings settings = settingsService.get();
        DecoyPageGWTDTO dto = new DecoyPageGWTDTO();
        dto.setEnabled(settings.isDecoyEnabled());
        dto.setTitle(settings.getDecoyTitle() == null ? "" : settings.getDecoyTitle());
        dto.setPages(new ArrayList<>());
        dto.setImages(new ArrayList<>());
        List<StoredPage> storedPages = files.pages();
        boolean indexHtml = false;
        for (StoredPage stored : storedPages) {
            if ("index.html".equalsIgnoreCase(stored.name())) {
                indexHtml = true;
                break;
            }
        }
        for (StoredPage stored : storedPages) {
            dto.getPages().add(row(stored, url(stored.name(), indexHtml, storedPages)));
        }
        for (StoredPage stored : files.images()) {
            DecoyFileGWTDTO row = row(stored, "/" + stored.name());
            dto.getImages().add(row);
        }
        StoredFavicon favicon = files.favicon();
        if (favicon != null) {
            dto.setFaviconPresent(true);
            dto.setFaviconName(favicon.name());
            dto.setFaviconSize(favicon.size());
            dto.setFaviconModified(rpc.formatInstant(favicon.modified()));
        }
        return dto;
    }

    private DecoyFileGWTDTO row(StoredPage stored, String address) {
        DecoyFileGWTDTO row = new DecoyFileGWTDTO();
        row.setName(stored.name());
        row.setUrl(address);
        row.setSize(stored.size());
        row.setModified(rpc.formatInstant(stored.modified()));
        return row;
    }

    static String url(String fileName, boolean indexHtml, List<StoredPage> pages) {
        if ("index.html".equalsIgnoreCase(fileName)) {
            return "/";
        }
        if ("index.md".equalsIgnoreCase(fileName)) {
            return indexHtml ? "/index.md" : "/";
        }
        if (fileName.regionMatches(true, fileName.length() - 5, ".html", 0, 5)) {
            return "/" + fileName.substring(0, fileName.length() - 5);
        }
        if (fileName.regionMatches(true, fileName.length() - 3, ".md", 0, 3)) {
            String stem = fileName.substring(0, fileName.length() - 3);
            for (StoredPage page : pages) {
                if ((stem + ".html").equalsIgnoreCase(page.name())) {
                    return "/" + fileName;
                }
            }
            return "/" + stem;
        }
        return "/" + fileName;
    }
}
