package io.github.connellite.proxy.decoy;

import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.HttpResponseStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class DecoyCatalogTest {

    @TempDir
    Path dataDir;

    @Test
    void routesPagesFaviconAndNotFoundOnlyWhileEnabled() throws Exception {
        DecoyFiles files = new DecoyFiles(dataDir);
        files.writePage("index.md", "# Welcome\n\nSee [About](about.md).\n".getBytes(StandardCharsets.UTF_8));
        files.writePage("about.md", "# About\n\nBody\n".getBytes(StandardCharsets.UTF_8));
        files.writeFavicon("mark.png", new byte[]{9, 8});
        DecoyCatalog catalog = new DecoyCatalog(files);
        catalog.reload(true, "Site");

        assertThat(catalog.active()).isTrue();
        DecoyAnswer home = catalog.answer(HttpMethod.GET, "/");
        assertThat(home.status()).isEqualTo(HttpResponseStatus.OK);
        assertThat(text(home)).contains("<title>Site</title>").contains("href=\"/about\"").contains("href=\"/favicon.png\"");

        DecoyAnswer about = catalog.answer(HttpMethod.GET, "/about.md");
        assertThat(about.status()).isEqualTo(HttpResponseStatus.OK);
        assertThat(text(about)).contains("<title>About</title>");

        DecoyAnswer missing = catalog.answer(HttpMethod.GET, "/missing");
        assertThat(missing.status()).isEqualTo(HttpResponseStatus.NOT_FOUND);
        assertThat(text(missing)).contains("<title>Not found</title>");

        DecoyAnswer connect = catalog.answer(HttpMethod.CONNECT, "example.com:443");
        assertThat(connect.status()).isEqualTo(HttpResponseStatus.METHOD_NOT_ALLOWED);
        assertThat(connect.body()).isEmpty();
        assertThat(catalog.answer(HttpMethod.POST, "/").status()).isEqualTo(HttpResponseStatus.METHOD_NOT_ALLOWED);
        DecoyAnswer options = catalog.answer(HttpMethod.OPTIONS, "/");
        assertThat(options.status()).isEqualTo(HttpResponseStatus.OK);
        assertThat(options.body()).isEmpty();
        assertThat(options.contentType()).isNull();
        DecoyAnswer optionsStar = catalog.answer(HttpMethod.OPTIONS, "*");
        assertThat(optionsStar.status()).isEqualTo(HttpResponseStatus.OK);
        assertThat(optionsStar.body()).isEmpty();
        DecoyAnswer optionsIcon = catalog.answer(HttpMethod.OPTIONS, "/favicon.png");
        assertThat(optionsIcon.status()).isEqualTo(HttpResponseStatus.OK);
        assertThat(optionsIcon.body()).isEmpty();
        DecoyAnswer optionsMissing = catalog.answer(HttpMethod.OPTIONS, "/missing");
        assertThat(optionsMissing.status()).isEqualTo(HttpResponseStatus.NOT_FOUND);
        assertThat(text(optionsMissing)).contains("<title>Not found</title>");
        assertThat(catalog.answer(HttpMethod.HEAD, "/").status()).isEqualTo(HttpResponseStatus.OK);
        assertThat(text(catalog.answer(HttpMethod.HEAD, "/"))).contains("<title>Site</title>");

        DecoyAnswer icon = catalog.answer(HttpMethod.GET, "/favicon.png");
        assertThat(icon.status()).isEqualTo(HttpResponseStatus.OK);
        assertThat(icon.contentType()).isEqualTo("image/png");
        assertThat(icon.body()).containsExactly(9, 8);
        assertThat(catalog.answer(HttpMethod.GET, "/favicon.ico").status()).isEqualTo(HttpResponseStatus.NOT_FOUND);

        catalog.reload(false, "Site");
        assertThat(catalog.active()).isFalse();
    }

    @Test
    void htmlPageWinsAndImagesAreServedBesideMarkdown() throws Exception {
        DecoyFiles files = new DecoyFiles(dataDir);
        files.writePage("index.md", "# From markdown\n\n![Malz](malt.png)\n".getBytes(StandardCharsets.UTF_8));
        files.writePage("index.html", "<h1>From html</h1><img src=\"malt.png\">".getBytes(StandardCharsets.UTF_8));
        files.writeImage("malt.png", new byte[]{7, 6});
        DecoyCatalog catalog = new DecoyCatalog(files);
        catalog.reload(true, "Site");

        assertThat(text(catalog.answer(HttpMethod.GET, "/"))).contains("From html").contains("src=\"/malt.png\"");
        assertThat(text(catalog.answer(HttpMethod.GET, "/index.md"))).contains("<title>Site</title>").contains("src=\"/malt.png\"");
        DecoyAnswer image = catalog.answer(HttpMethod.GET, "/malt.png");
        assertThat(image.status()).isEqualTo(HttpResponseStatus.OK);
        assertThat(image.contentType()).isEqualTo("image/png");
        assertThat(image.body()).containsExactly(7, 6);
        assertThat(catalog.answer(HttpMethod.OPTIONS, "/malt.png").status()).isEqualTo(HttpResponseStatus.OK);
        assertThat(catalog.answer(HttpMethod.OPTIONS, "/malt.png").body()).isEmpty();
        assertThat(catalog.answer(HttpMethod.OPTIONS, "/nope.png").status()).isEqualTo(HttpResponseStatus.NOT_FOUND);
    }

    @Test
    void staysActiveWithoutAHomePageAndRejectsConnect() throws Exception {
        DecoyFiles files = new DecoyFiles(dataDir);
        files.writePage("about.md", "# About\n".getBytes(StandardCharsets.UTF_8));
        DecoyCatalog catalog = new DecoyCatalog(files);
        catalog.reload(true, null);

        assertThat(catalog.active()).isTrue();
        assertThat(catalog.answer(HttpMethod.GET, "/").status()).isEqualTo(HttpResponseStatus.NOT_FOUND);
        assertThat(catalog.answer(HttpMethod.GET, "/about").status()).isEqualTo(HttpResponseStatus.OK);
        DecoyAnswer connect = catalog.answer(HttpMethod.CONNECT, "example.com:443");
        assertThat(connect.status()).isEqualTo(HttpResponseStatus.METHOD_NOT_ALLOWED);
        assertThat(connect.body()).isEmpty();
    }

    private static String text(DecoyAnswer answer) {
        return new String(answer.body(), StandardCharsets.UTF_8);
    }
}
