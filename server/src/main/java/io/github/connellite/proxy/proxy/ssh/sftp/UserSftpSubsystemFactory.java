package io.github.connellite.proxy.proxy.ssh.sftp;

import lombok.extern.slf4j.Slf4j;
import org.apache.sshd.common.file.FileSystemFactory;
import org.apache.sshd.common.session.SessionContext;
import org.apache.sshd.sftp.server.SftpSubsystem;
import org.apache.sshd.server.channel.ChannelSession;
import org.apache.sshd.server.command.Command;
import org.apache.sshd.server.session.ServerSession;
import org.apache.sshd.server.subsystem.SubsystemFactory;
import org.apache.sshd.sftp.server.SftpSubsystemFactory;

import java.io.IOException;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * {@code sftp} subsystem: users with SFTP access get a real SFTP server rooted at their folder
 * (see {@link SftpRootFileSystemFactory}), read-only when the grant says so
 * (see {@link ReadOnlyAwareSftpFileSystemAccessor}); everyone else gets {@link SftpNoticeSubsystem}.
 * Access is resolved on every channel open, so admin changes apply to new connections.
 */
@Slf4j
public final class UserSftpSubsystemFactory implements SubsystemFactory {

    private final Function<ServerSession, Optional<SftpGrant>> grantResolver;
    private final SftpSubsystemFactory readOnly = configurator(true);
    private final SftpSubsystemFactory writable = configurator(false);

    private static SftpSubsystemFactory configurator(boolean readOnly) {
        return new SftpSubsystemFactory.Builder()
                .withFileSystemAccessor(new ReadOnlyAwareSftpFileSystemAccessor(readOnly))
                .build();
    }

    public UserSftpSubsystemFactory(Function<ServerSession, Optional<SftpGrant>> grantResolver) {
        this.grantResolver = Objects.requireNonNull(grantResolver, "grantResolver");
    }

    @Override
    public String getName() {
        return SftpNoticeSubsystem.NAME;
    }

    @Override
    public Command createSubsystem(ChannelSession channel) throws IOException {
        ServerSession session = channel.getServerSession();
        Optional<SftpGrant> grant = resolve(session);
        if (grant.isEmpty()) {
            return new SftpNoticeSubsystem();
        }
        // Each channel keeps its own root and permissions, even if an administrator changes
        // the assignment before the next channel opens on this same SSH connection.
        SftpGrant selected = grant.get();
        return new SftpSubsystem(channel, selected.readOnly() ? readOnly : writable) {
            @Override
            public void setFileSystemFactory(FileSystemFactory ignored, SessionContext context) throws IOException {
                setFileSystem(new SftpRootFileSystemFactory(selected.root()).createFileSystem(context));
            }
        };
    }

    private Optional<SftpGrant> resolve(ServerSession session) {
        if (session == null) {
            return Optional.empty();
        }
        try {
            return grantResolver.apply(session);
        } catch (RuntimeException ex) {
            log.warn("Failed to resolve SFTP access for {}: {}", session.getUsername(), ex.toString());
            return Optional.empty();
        }
    }
}
