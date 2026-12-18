package io.github.connellite.proxy.proxy.ssh.sftp;

import org.apache.sshd.common.file.FileSystemFactory;
import org.apache.sshd.common.session.SessionContext;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Objects;

/**
 * Chroot for SFTP: the user's folder becomes {@code /}. Paths that resolve outside the root are rejected,
 * including through {@code ..} and links on disk (see {@link ConfinedRootedFileSystemProvider}).
 * Same approach as {@link org.apache.sshd.common.file.virtualfs.VirtualFileSystemFactory}, but the root
 * comes from the current channel's grant.
 */
public final class SftpRootFileSystemFactory implements FileSystemFactory {

    private final Path root;

    /** Server default denies access unless the SFTP channel supplies its own root. */
    public SftpRootFileSystemFactory() {
        this.root = null;
    }

    public SftpRootFileSystemFactory(Path root) {
        this.root = Objects.requireNonNull(root);
    }

    @Override
    public Path getUserHomeDir(SessionContext session) {
        return root;
    }

    @Override
    public FileSystem createFileSystem(SessionContext session) throws IOException {
        if (root == null) {
            throw new IOException("Missing SFTP channel root");
        }
        return new ConfinedRootedFileSystemProvider().newFileSystem(root, Collections.emptyMap());
    }
}
