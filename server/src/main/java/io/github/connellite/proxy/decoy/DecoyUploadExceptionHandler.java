package io.github.connellite.proxy.decoy;

import org.jsoup.nodes.Document;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

/**
 * FileUpload reads the iframe body. Failures stay on these two posts and come back as text,
 * not the admin error page.
 */
@ControllerAdvice(assignableTypes = DecoyUploadController.class)
public class DecoyUploadExceptionHandler {

    private static final MediaType HTML = MediaType.parseMediaType("text/html;charset=UTF-8");

    @ExceptionHandler(Exception.class)
    public ResponseEntity<String> uploadFailed(Exception ex) {
        String message = ex.getMessage() == null ? "Upload failed" : ex.getMessage();
        return ResponseEntity.badRequest()
                .header("X-Frame-Options", "SAMEORIGIN")
                .contentType(HTML)
                .body(htmlText(message));
    }

    /** Jsoup escapes the message so it cannot become markup inside the iframe. */
    private static String htmlText(String value) {
        Document shell = Document.createShell("");
        shell.body().text(value);
        return shell.body().html();
    }
}
