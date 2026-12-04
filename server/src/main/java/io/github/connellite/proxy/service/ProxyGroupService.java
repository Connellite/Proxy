package io.github.connellite.proxy.service;

import io.github.connellite.proxy.directory.AdDirectoryService;
import io.github.connellite.proxy.dto.AdGroupRecord;
import io.github.connellite.proxy.model.ProxyGroup;
import io.github.connellite.proxy.repository.ProxyGroupRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProxyGroupService {

    private final ProxyGroupRepository repository;
    private final AdDirectoryService directoryService;

    @Transactional(readOnly = true)
    public List<ProxyGroup> findAll() {
        return repository.findAllByOrderByNameAsc();
    }

    /** Upper-cased SIDs of imported groups. */
    @Transactional(readOnly = true)
    public Set<String> importedExternalNames() {
        return repository.findAll().stream()
                .map(group -> normalize(group.getExternalName()))
                .collect(Collectors.toSet());
    }

    @Transactional
    public void setAccess(long id, boolean sshAccess, boolean uiAccess) {
        ProxyGroup group = repository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Group not found: " + id));
        group.setSshAccess(sshAccess);
        group.setUiAccess(uiAccess);
        repository.save(group);
    }

    @Transactional
    public void remove(long id) {
        repository.deleteById(id);
    }

    /**
     * Imports groups picked in the dialog. Each one is looked up again with the group-by-name filter and
     * kept only if AD returns the same SID, so the browser cannot add arbitrary SIDs. New groups start
     * without access; already imported ones get their name refreshed.
     *
     * @return how many groups were added
     */
    public int importGroups(Collection<AdGroupRecord> requested) {
        int added = 0;
        for (AdGroupRecord wanted : requested) {
            if (StringUtils.isBlank(wanted.name()) || StringUtils.isBlank(wanted.externalName())) {
                continue;
            }
            Optional<AdGroupRecord> confirmed = directoryService.findGroupsByName(wanted.name()).stream()
                    .filter(found -> found.externalName().equalsIgnoreCase(wanted.externalName().trim()))
                    .findFirst();
            if (confirmed.isEmpty()) {
                throw new IllegalArgumentException("Group not found in AD: " + wanted.name());
            }
            if (upsert(confirmed.get())) {
                added++;
            }
        }
        return added;
    }

    /** True when any of the user's group SIDs belongs to an imported group with SSH access. */
    @Transactional(readOnly = true)
    public boolean hasSshAccess(Collection<String> groupExternalNames) {
        return memberOfAny(groupExternalNames, repository.findBySshAccessTrue());
    }

    /** True when any of the user's group SIDs belongs to an imported group with admin UI access. */
    @Transactional(readOnly = true)
    public boolean hasUiAccess(Collection<String> groupExternalNames) {
        return memberOfAny(groupExternalNames, repository.findByUiAccessTrue());
    }

    /** True when at least one imported group grants admin UI access. */
    @Transactional(readOnly = true)
    public boolean anyUiAccess() {
        return !repository.findByUiAccessTrue().isEmpty();
    }

    private static boolean memberOfAny(Collection<String> groupExternalNames, List<ProxyGroup> allowed) {
        if (groupExternalNames == null || groupExternalNames.isEmpty()) {
            return false;
        }
        Set<String> memberOf = groupExternalNames.stream()
                .map(ProxyGroupService::normalize)
                .collect(Collectors.toSet());
        return allowed.stream()
                .anyMatch(group -> memberOf.contains(normalize(group.getExternalName())));
    }

    private boolean upsert(AdGroupRecord group) {
        Optional<ProxyGroup> existing = repository.findByExternalNameIgnoreCase(group.externalName());
        if (existing.isPresent()) {
            ProxyGroup current = existing.get();
            if (!group.name().equals(current.getName())) {
                current.setName(group.name());
                repository.save(current);
            }
            return false;
        }
        ProxyGroup created = new ProxyGroup();
        created.setName(group.name());
        created.setExternalName(group.externalName());
        repository.save(created);
        log.info("Imported AD group {} ({})", group.name(), group.externalName());
        return true;
    }

    private static String normalize(String sid) {
        return sid == null ? "" : sid.trim().toUpperCase(Locale.ROOT);
    }
}
