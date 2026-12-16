package io.github.connellite.proxy.tunnel.clipboard;

import com.sun.jna.Pointer;
import io.github.connellite.proxy.util.jna.Win32Failure;
import io.github.connellite.proxy.util.jna.binding.WindowsClipboard;
import io.github.connellite.proxy.util.jna.binding.WindowsKernel;
import io.github.connellite.proxy.util.jna.binding.WindowsShell;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static io.github.connellite.proxy.tunnel.clipboard.ClipboardFormats.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Use real Win32 memory, window and HDROP functions, without touching the user's clipboard. */
@EnabledOnOs(OS.WINDOWS)
class WindowsClipboardAccessTest {
    private final Map<Integer, Pointer> handles = new HashMap<>();
    private final WindowsClipboard user = mock(WindowsClipboard.class);
    private final WindowsClipboardAccess access = new WindowsClipboardAccess(user);

    WindowsClipboardAccessTest() {
        when(user.CreateWindowExW(anyInt(), any(), any(), anyInt(), anyInt(), anyInt(), anyInt(), anyInt(),
                any(), any(), any(), any())).thenAnswer(call -> call.getMethod().invoke(WindowsClipboard.instance(), call.getArguments()));
        when(user.DestroyWindow(any())).thenAnswer(call -> WindowsClipboard.instance().DestroyWindow(call.getArgument(0)));
        when(user.RegisterClipboardFormatW(any())).thenReturn(0xc010);
        when(user.OpenClipboard(any())).thenReturn(true);
        when(user.EmptyClipboard()).thenReturn(true);
        when(user.SetClipboardData(anyInt(), any())).thenAnswer(call -> {
            Pointer handle = call.getArgument(1);
            handles.put(call.getArgument(0), handle);
            return handle;
        });
        when(user.IsClipboardFormatAvailable(anyInt())).thenAnswer(call -> handles.containsKey(call.getArgument(0)));
        when(user.GetClipboardData(anyInt())).thenAnswer(call -> handles.get(call.getArgument(0)));
    }

    @AfterEach
    void release() {
        handles.values().forEach(handle -> WindowsKernel.instance().GlobalFree(handle));
    }

    @Test
    void pollingSurvivesNativeLinkageFailure() {
        when(user.GetClipboardSequenceNumber()).thenThrow(new UnsatisfiedLinkError()).thenReturn(41);
        var channel = new io.netty.channel.embedded.EmbeddedChannel();
        var session = new ClipboardSession(access, mock(ClipboardSession.Wire.class),
                channel.eventLoop(), Runnable::run, true);
        try {
            session.start();
            session.poll();
            session.poll();
            verify(user).OpenClipboard(null);
        } finally {
            session.stop();
            channel.finishAndReleaseAll();
        }
    }

    @Test
    void unicodeAndSequenceNumber() {
        byte[] text = "Проверка\r\n📋".getBytes(UTF_8);
        assertThat(access.write(TEXT, text)).isTrue();
        verify(user).OpenClipboard(notNull());
        when(user.GetClipboardSequenceNumber()).thenReturn(42);
        assertThat(access.snapshot().get(0).body()).isEqualTo(text);
        assertThat(access.snapshot().get(0).body()).isEqualTo(text);
        verify(user, times(1)).GetClipboardData(13);
    }

    @Test
    void busyClipboardDoesNotClearContentsAndCanRecover() {
        when(user.OpenClipboard(any())).thenReturn(false, true);
        assertThatThrownBy(() -> access.write(TEXT, new byte[]{1}))
                .isInstanceOf(Win32Failure.class);
        verify(user, never()).EmptyClipboard();
        verify(user).DestroyWindow(notNull());
        assertThat(access.write(TEXT, new byte[]{1})).isTrue();
    }

    @Test
    void unicodeFileDrop(@TempDir Path temp) throws Exception {
        Path file = Files.writeString(temp.resolve("пример.txt"), "данные");
        byte[] body = ClipboardFiles.encode(List.of(file));
        assertThat(access.write(FILES, body)).isTrue();
        try {
            assertThat(access.snapshot().get(0).body()).isEqualTo(body);
        } finally {
            char[] path = new char[32768];
            int len = WindowsShell.instance().DragQueryFileW(handles.get(15), 0, path, path.length);
            Path created = Path.of(new String(path, 0, len));
            assertThat(created.getParent().getFileName().toString()).startsWith("tunnel-clipboard-");
            Files.delete(created);
            Files.delete(created.getParent());
        }
    }

    @Test
    void pngAndBitmapRoundTrip() throws Exception {
        BufferedImage image = new BufferedImage(3, 2, BufferedImage.TYPE_INT_RGB);
        image.setRGB(1, 0, 0xff123456);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        byte[] png = out.toByteArray();
        assertThat(WindowsBitmap.pngPayload(Arrays.copyOf(png, png.length + 8))).isEqualTo(png);
        assertThat(access.write(PNG, png)).isTrue();
        assertThat(access.snapshot().get(0).body()).isEqualTo(png);
        when(user.IsClipboardFormatAvailable(0xc010)).thenReturn(false);
        byte[] converted = access.snapshot().get(0).body();
        assertThat(AwtClipboardAccess.readPng(converted).getRGB(1, 0)).isEqualTo(0xff123456);
    }
}
