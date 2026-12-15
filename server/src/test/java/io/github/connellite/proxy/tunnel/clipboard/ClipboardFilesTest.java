package io.github.connellite.proxy.tunnel.clipboard;

import org.junit.jupiter.api.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ClipboardFilesTest {

    @Test
    void roundTripKeepsTheFileNameAndBytes() throws Exception {
        Path directory = Files.createTempDirectory("clipboard-files-");
        Path source = directory.resolve("note.txt");
        byte[] body = "hello file".getBytes(StandardCharsets.UTF_8);
        Files.write(source, body);
        byte[] encoded = ClipboardFiles.encode(List.of(source));
        List<ClipboardFiles.NamedBytes> decoded = ClipboardFiles.decode(encoded);
        assertThat(decoded).hasSize(1);
        assertThat(decoded.get(0).name()).isEqualTo("note.txt");
        assertThat(decoded.get(0).body()).isEqualTo(body);
        List<File> restored = ClipboardFiles.materialize(encoded);
        assertThat(restored).hasSize(1);
        assertThat(restored.get(0).getName()).isEqualTo("note.txt");
        assertThat(Files.readAllBytes(restored.get(0).toPath())).isEqualTo(body);
    }
}
