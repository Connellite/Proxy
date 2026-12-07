package io.github.connellite.proxy.decoy;

import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

/**
 * Multipart targets for {@code FileUpload}. GWT RPC cannot carry the file bytes.
 */
@Controller
@RequiredArgsConstructor
public class DecoyUploadController {

    private static final MediaType HTML = MediaType.parseMediaType("text/html;charset=UTF-8");

    private final DecoyCatalog catalog;

    @PostMapping("/proxyAdmin/rpc/decoy-upload")
    public ResponseEntity<String> uploadPage(@RequestParam("file") MultipartFile file) throws IOException {
        catalog.savePage(file.getOriginalFilename(), file.getBytes());
        return stored();
    }

    @PostMapping("/proxyAdmin/rpc/decoy-image-upload")
    public ResponseEntity<String> uploadImage(@RequestParam("file") MultipartFile file) throws IOException {
        catalog.saveImage(file.getOriginalFilename(), file.getBytes());
        return stored();
    }

    @PostMapping("/proxyAdmin/rpc/decoy-favicon-upload")
    public ResponseEntity<String> uploadFavicon(@RequestParam("file") MultipartFile file) throws IOException {
        catalog.saveFavicon(file.getOriginalFilename(), file.getBytes());
        return stored();
    }

    private static ResponseEntity<String> stored() {
        return ResponseEntity.ok().header("X-Frame-Options", "SAMEORIGIN").contentType(HTML).body("ok");
    }
}
