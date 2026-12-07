package io.github.connellite.proxy.decoy;

import lombok.extern.slf4j.Slf4j;
import org.jsoup.nodes.Document;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

import java.io.IOException;

/**
 * FileUpload reads the iframe body. Failures stay on these two posts and come back as text,
 * not the admin error page.
 */
@Slf4j
@ControllerAdvice(assignableTypes = DecoyUploadController.class)
public class DecoyUploadExceptionHandler {

    private static final MediaType HTML = MediaType.parseMediaType("text/html;charset=UTF-8");

    @ExceptionHandler({IllegalArgumentException.class, IOException.class})
    public ResponseEntity<String> uploadFailed(Exception ex) {
        log.warn("Decoy upload failed: {}", ex.toString());
        String message = ex.getMessage() == null ? "Upload failed" : ex.getMessage();
        return ResponseEntity.badRequest()
                .header("X-Frame-Options", "SAMEORIGIN")
                .contentType(HTML)
                .body(htmlText(message));
    }

    /**
     * The hidden form frame opens this address with GET before the file is posted.
     * That is not a failed upload.
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<String> ignoredGet(HttpRequestMethodNotSupportedException ex) {
        return ResponseEntity.ok().header("X-Frame-Options", "SAMEORIGIN").contentType(HTML).body("");
    }

    /** Jsoup escapes the message so it cannot become markup inside the iframe. */
    private static String htmlText(String value) {
        Document shell = Document.createShell("");
        shell.body().text(value);
        return shell.body().html();
    }
}
