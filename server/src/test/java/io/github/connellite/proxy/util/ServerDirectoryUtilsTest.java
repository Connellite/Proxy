package io.github.connellite.proxy.util;

import io.github.connellite.proxy.dto.DirectoryListing;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ServerDirectoryUtilsTest {

    @TempDir
    Path tempDir;

    @Test
    void listsOnlySubdirectoriesSorted() throws IOException {
        Files.createDirectories(tempDir.resolve("beta"));
        Files.createDirectories(tempDir.resolve("Alpha"));
        Files.createDirectories(tempDir.resolve("a10"));
        Files.createDirectories(tempDir.resolve("a2"));
        Files.writeString(tempDir.resolve("file.txt"), "x");

        DirectoryListing listing = ServerDirectoryUtils.list(tempDir.toString());

        assertThat(listing.path()).isEqualTo(tempDir.normalize().toString());
        assertThat(listing.directories()).containsExactly(
                tempDir.resolve("a2").toString(),
                tempDir.resolve("a10").toString(),
                tempDir.resolve("Alpha").toString(),
                tempDir.resolve("beta").toString());
        assertThat(listing.files()).containsExactly(tempDir.resolve("file.txt").toString());
    }

    @Test
    void blankPathListsRoots() {
        DirectoryListing listing = ServerDirectoryUtils.list(" ");
        assertThat(listing.path()).isNull();
        assertThat(listing.directories()).isNotEmpty();
        assertThat(listing.files()).isEmpty();
    }

    @Test
    void createsSubfolder() {
        String created = ServerDirectoryUtils.create(tempDir.toString(), " share ");
        assertThat(created).isEqualTo(tempDir.resolve("share").toString());
        assertThat(Files.isDirectory(tempDir.resolve("share"))).isTrue();
    }

    @Test
    void rejectsNamesThatLeaveTheParent() {
        for (String name : new String[] {"..", ".", "a/b", "a\\b", "..\\x", "c:", ""}) {
            assertThatThrownBy(() -> ServerDirectoryUtils.create(tempDir.toString(), name))
                    .as(name)
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void rejectsExistingFolder() throws IOException {
        Files.createDirectories(tempDir.resolve("taken"));
        assertThatThrownBy(() -> ServerDirectoryUtils.create(tempDir.toString(), "taken"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("already exists");
    }
}
