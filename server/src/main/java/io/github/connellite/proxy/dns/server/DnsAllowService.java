package io.github.connellite.proxy.dns.server;

import io.github.connellite.proxy.dns.DnsRelayCatalog;
import io.github.connellite.proxy.model.DnsAllow;
import io.github.connellite.proxy.model.Doh3Allow;
import io.github.connellite.proxy.model.DohAllow;
import io.github.connellite.proxy.model.DoqAllow;
import io.github.connellite.proxy.model.DotAllow;
import io.github.connellite.proxy.repository.DnsAllowRepository;
import io.github.connellite.proxy.repository.Doh3AllowRepository;
import io.github.connellite.proxy.repository.DohAllowRepository;
import io.github.connellite.proxy.repository.DoqAllowRepository;
import io.github.connellite.proxy.repository.DotAllowRepository;
import io.github.connellite.proxy.util.AllowNetworks;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

@Service
@RequiredArgsConstructor
public class DnsAllowService {

    private final DnsAllowRepository dnsRepository;
    private final DohAllowRepository dohRepository;
    private final Doh3AllowRepository doh3Repository;
    private final DotAllowRepository dotRepository;
    private final DoqAllowRepository doqRepository;
    private final DnsRelayCatalog catalog;

    @Transactional(readOnly = true)
    public List<DnsAllow> dnsAllows() {
        return dnsRepository.findAllByOrderByCidrAsc();
    }

    @Transactional(readOnly = true)
    public List<DohAllow> dohAllows() {
        return dohRepository.findAllByOrderByCidrAsc();
    }

    @Transactional(readOnly = true)
    public List<Doh3Allow> doh3Allows() {
        return doh3Repository.findAllByOrderByCidrAsc();
    }

    @Transactional(readOnly = true)
    public List<DotAllow> dotAllows() {
        return dotRepository.findAllByOrderByCidrAsc();
    }

    @Transactional(readOnly = true)
    public List<DoqAllow> doqAllows() {
        return doqRepository.findAllByOrderByCidrAsc();
    }

    @Transactional
    public void saveDns(String raw) {
        save(raw, dnsRepository::existsByCidr, cidr -> {
            DnsAllow row = new DnsAllow();
            row.setCidr(cidr);
            dnsRepository.save(row);
        });
    }

    @Transactional
    public void deleteDns(long id) {
        delete(id, dnsRepository::existsById, dnsRepository::deleteById);
    }

    @Transactional
    public void saveDoh(String raw) {
        save(raw, dohRepository::existsByCidr, cidr -> {
            DohAllow row = new DohAllow();
            row.setCidr(cidr);
            dohRepository.save(row);
        });
    }

    @Transactional
    public void deleteDoh(long id) {
        delete(id, dohRepository::existsById, dohRepository::deleteById);
    }

    @Transactional
    public void saveDoh3(String raw) {
        save(raw, doh3Repository::existsByCidr, cidr -> {
            Doh3Allow row = new Doh3Allow();
            row.setCidr(cidr);
            doh3Repository.save(row);
        });
    }

    @Transactional
    public void deleteDoh3(long id) {
        delete(id, doh3Repository::existsById, doh3Repository::deleteById);
    }

    @Transactional
    public void saveDot(String raw) {
        save(raw, dotRepository::existsByCidr, cidr -> {
            DotAllow row = new DotAllow();
            row.setCidr(cidr);
            dotRepository.save(row);
        });
    }

    @Transactional
    public void deleteDot(long id) {
        delete(id, dotRepository::existsById, dotRepository::deleteById);
    }

    @Transactional
    public void saveDoq(String raw) {
        save(raw, doqRepository::existsByCidr, cidr -> {
            DoqAllow row = new DoqAllow();
            row.setCidr(cidr);
            doqRepository.save(row);
        });
    }

    @Transactional
    public void deleteDoq(long id) {
        delete(id, doqRepository::existsById, doqRepository::deleteById);
    }

    private void save(String raw, Predicate<String> exists, Consumer<String> insert) {
        String cidr = AllowNetworks.canonical(raw);
        if (exists.test(cidr)) {
            throw new IllegalArgumentException("Network already listed: " + cidr);
        }
        insert.accept(cidr);
        afterCommit();
    }

    private void delete(long id, Predicate<Long> exists, Consumer<Long> remove) {
        if (!exists.test(id)) {
            throw new IllegalArgumentException("Network not found");
        }
        remove.accept(id);
        afterCommit();
    }

    private void afterCommit() {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                catalog.reload();
            }
        });
    }
}
