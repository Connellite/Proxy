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
    void keepsOnlyTheFileNameFromABrowserPath() throws IOException {
        DecoyFiles files = new DecoyFiles(dataDir);

        files.writePage("C:\\fakepath\\secret.md", "x".getBytes(StandardCharsets.UTF_8));
        files.writePage("a/b.md", "y".getBytes(StandardCharsets.UTF_8));

        assertThat(Files.readString(dataDir.resolve("decoy").resolve("secret.md"))).isEqualTo("x");
        assertThat(Files.readString(dataDir.resolve("decoy").resolve("b.md"))).isEqualTo("y");
        assertThat(dataDir.resolve("secret.md")).doesNotExist();
        assertThatThrownBy(() -> files.writePage("note.txt", "x".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> files.writePage("empty.md", new byte[0]))
                .isInstanceOf(IllegalArgumentException.class);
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

    @Test
    void storesAnImageAndRefusesToReplaceTheFavicon() throws IOException {
        DecoyFiles files = new DecoyFiles(dataDir);
        files.writeImage("malt.png", new byte[]{4, 5});
        files.writeFavicon("icon.png", new byte[]{1});

        assertThat(files.readImage("malt.png")).containsExactly(4, 5);
        files.writeImage("C:\\fakepath\\Bier Bild.png", new byte[]{8});
        assertThat(files.readImage("Bier Bild.png")).containsExactly(8);
        assertThatThrownBy(() -> files.writeImage("malt.png", new byte[0]))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> files.writeImage("favicon.png", new byte[]{2}))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(files.readImage("malt.png")).containsExactly(4, 5);
        assertThat(Files.readAllBytes(dataDir.resolve("decoy").resolve("favicon.png"))).containsExactly(1);
    }
}
