package io.github.connellite.proxy.service;

import io.github.connellite.proxy.dto.AuthenticatedSession;
import io.github.connellite.proxy.model.ProxyGroup;
import io.github.connellite.proxy.model.ProxyUser;
import io.github.connellite.proxy.repository.ProxyGroupRepository;
import io.github.connellite.proxy.model.SftpAccess;
import io.github.connellite.proxy.proxy.ssh.sftp.SftpGrant;
import io.github.connellite.proxy.repository.ProxyUserRepository;
import io.github.connellite.proxy.repository.SftpAccessRepository;
import io.github.connellite.proxy.util.ServerDirectoryUtils;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.Optional;

/** Personal and inherited SFTP folders. */
@Service
@RequiredArgsConstructor
public class SftpAccessService {

    private final SftpAccessRepository repository;
    private final ProxyUserRepository userRepository;
    private final ProxyGroupRepository groupRepository;
    private final SettingsService settingsService;

    @Transactional(readOnly = true)
    public List<SftpAccess> findAll() {
        return repository.findAll();
    }

    /**
     * Grants SFTP access or changes it. A blank {@code path} removes access. Otherwise the path must
     * be an existing absolute directory and is stored in its real (resolved) form.
     */
    @Transactional
    public void save(String userId, String path, boolean readOnly) {
        ProxyUser user = userRepository.findById(StringUtils.trimToEmpty(userId))
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + userId));
        String root = normalizeRoot(path);
        if (root == null) {
            remove(user.getId());
            return;
        }
        SftpAccess access = repository.findById(user.getId()).orElseGet(() -> {
            SftpAccess created = new SftpAccess();
            created.setUser(user);
            return created;
        });
        access.setRootPath(root);
        access.setReadOnly(readOnly);
        repository.save(access);
    }

    @Transactional
    public void remove(String userId) {
        if (userId != null && repository.existsById(userId)) {
            repository.deleteById(userId);
        }
    }

    @Transactional
    public void saveGroup(long groupId, String path, boolean readOnly, int priority) {
        ProxyGroup group = groupRepository.findById(groupId)
                .orElseThrow(() -> new IllegalArgumentException("Group not found: " + groupId));
        if (!settingsService.get().isSshEnabled() || !group.isSshAccess()) {
            throw new IllegalStateException("Enable the SSH proxy and SSH access for this group first");
        }
        String root = normalizeRoot(path);
        group.setSftpRootPath(root);
        group.setSftpReadOnly(root != null && readOnly);
        group.setSftpPriority(root == null ? 0 : priority);
        groupRepository.save(group);
    }

    /** Choose the assignment before checking the disk. A missing folder must never expose another root. */
    @Transactional(readOnly = true)
    public Optional<SftpGrant> findGrant(AuthenticatedSession session) {
        Optional<SftpAccess> personal = repository.findById(session.userId());
        if (personal.isPresent()) {
            SftpAccess access = personal.get();
            return grant(access.getRootPath(), access.isReadOnly());
        }
        if (session.groupExternalNames().isEmpty()) {
            return Optional.empty();
        }
        Set<String> membership = session.groupExternalNames().stream()
                .map(ProxyGroupService::normalize).collect(Collectors.toSet());
        return groupRepository.findBySshAccessTrue().stream()
                .filter(group -> StringUtils.isNotBlank(group.getSftpRootPath()))
                .filter(group -> membership.contains(ProxyGroupService.normalize(group.getExternalName())))
                .min(Comparator.comparingInt(ProxyGroup::getSftpPriority).reversed().thenComparing(ProxyGroup::getId))
                .flatMap(group -> grant(group.getSftpRootPath(), group.isSftpReadOnly()));
    }

    private static Optional<SftpGrant> grant(String path, boolean readOnly) {
        if (StringUtils.isBlank(path)) {
            return Optional.empty();
        }
        Path root = Path.of(path);
        return root.isAbsolute() && ServerDirectoryUtils.isBrowsable(root)
                ? Optional.of(new SftpGrant(root, readOnly)) : Optional.empty();
    }

    static String normalizeRoot(String value) {
        String trimmed = StringUtils.trimToNull(value);
        if (trimmed == null) {
            return null;
        }
        Path path;
        try {
            path = Path.of(trimmed);
        } catch (InvalidPathException ex) {
            throw new IllegalArgumentException("Invalid folder path: " + trimmed);
        }
        if (!path.isAbsolute()) {
            throw new IllegalArgumentException("SFTP folder must be an absolute path: " + trimmed);
        }
        if (!Files.isDirectory(path)) {
            throw new IllegalArgumentException("SFTP folder does not exist or is not a directory: " + trimmed);
        }
        if (!ServerDirectoryUtils.isBrowsable(path)) {
            throw new IllegalArgumentException("The server process has no read access to the SFTP folder: " + trimmed);
        }
        String real;
        try {
            real = path.toRealPath().toString();
        } catch (IOException ex) {
            throw new IllegalArgumentException("Cannot access SFTP folder: " + trimmed);
        }
        if (real.length() > 1024) {
            throw new IllegalArgumentException("SFTP folder path must be at most 1024 characters");
        }
        return real;
    }
}
