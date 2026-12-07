package io.github.connellite.proxy.decoy;

import lombok.RequiredArgsConstructor;
import org.jsoup.nodes.Document;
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
    public ResponseEntity<String> uploadPage(@RequestParam("file") MultipartFile file) {
        return store(file, true);
    }

    @PostMapping("/proxyAdmin/rpc/decoy-favicon-upload")
    public ResponseEntity<String> uploadFavicon(@RequestParam("file") MultipartFile file) {
        return store(file, false);
    }

    private ResponseEntity<String> store(MultipartFile file, boolean page) {
        try {
            byte[] bytes = file.getBytes();
            if (page) {
                catalog.savePage(file.getOriginalFilename(), bytes);
            } else {
                catalog.saveFavicon(file.getOriginalFilename(), bytes);
            }
            return ResponseEntity.ok().header("X-Frame-Options", "SAMEORIGIN").contentType(HTML).body("ok");
        } catch (RuntimeException | IOException ex) {
            String message = ex.getMessage() == null ? "Upload failed" : ex.getMessage();
            return ResponseEntity.badRequest()
                    .header("X-Frame-Options", "SAMEORIGIN")
                    .contentType(HTML)
                    .body(htmlText(message));
        }
    }

    /** The iframe reads this text. Jsoup escapes it so the message cannot become markup. */
    static String htmlText(String value) {
        Document shell = Document.createShell("");
        shell.body().text(value == null ? "" : value);
        return shell.body().html();
    }
}
