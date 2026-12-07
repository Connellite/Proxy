package io.github.connellite.proxy.decoy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DecoyFilesTest {

    @TempDir
    Path dataDir;

    @Test
    void storesReplacesAndDeletesAPageInsideTheDecoyDirectory() throws IOException {
        DecoyFiles files = new DecoyFiles(dataDir);
        files.writePage("about.md", "first".getBytes(StandardCharsets.UTF_8));
        files.writePage("about.md", "second".getBytes(StandardCharsets.UTF_8));

        Path stored = dataDir.resolve("decoy").resolve("about.md");
        assertThat(stored).hasContent("second");
        assertThat(files.pages()).extracting(StoredPage::name).containsExactly("about.md");

        files.writePage("index.md", "home".getBytes(StandardCharsets.UTF_8));
        files.deletePage("about.md");

        assertThat(stored).doesNotExist();
        assertThat(Files.readString(dataDir.resolve("decoy").resolve("index.md"))).isEqualTo("home");
    }

    @Test
    void rejectsAPathAndAnEmptyMarkdownFile() {
        DecoyFiles files = new DecoyFiles(dataDir);

        assertThatThrownBy(() -> files.writePage("../secret.md", "x".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> files.writePage("a/b.md", "x".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> files.writePage("note.txt", "x".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> files.writePage("empty.md", new byte[0]))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(dataDir.resolve("decoy")).doesNotExist();
    }

    @Test
    void replacesAFaviconAndDropsThePreviousExtension() throws IOException {
        DecoyFiles files = new DecoyFiles(dataDir);
        files.writeFavicon("icon.png", new byte[]{1, 2});
        files.writeFavicon("icon.ico", new byte[]{3});

        assertThat(dataDir.resolve("decoy").resolve("favicon.png")).doesNotExist();
        assertThat(Files.readAllBytes(dataDir.resolve("decoy").resolve("favicon.ico"))).containsExactly(3);
        assertThat(files.favicon().contentType()).isEqualTo("image/x-icon");

        files.deleteFavicon();
        assertThat(files.favicon()).isNull();
    }

    @Test
    void rejectsAnUnknownFaviconExtensionWithoutTouchingTheOldFile() throws IOException {
        DecoyFiles files = new DecoyFiles(dataDir);
        files.writeFavicon("icon.png", new byte[]{1});

        assertThatThrownBy(() -> files.writeFavicon("icon.bmp", new byte[]{2}))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> files.writeFavicon("icon.png", new byte[0]))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(Files.readAllBytes(dataDir.resolve("decoy").resolve("favicon.png"))).containsExactly(1);
    }
}
