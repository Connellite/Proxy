package io.github.connellite.proxy.model;

#if SPRING_BOOT_3
import jakarta.persistence.Cacheable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
#else
import javax.persistence.Cacheable;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;
#endif
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Cache;
import org.hibernate.annotations.CacheConcurrencyStrategy;

/**
 * One request header a published site sets toward its upstream. It replaces the header the client sent.
 * Names are unique per site regardless of case; the service checks that, the constraint is case-sensitive.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "SITE_HEADER", uniqueConstraints = @UniqueConstraint(
        name = "UK_SITE_HEADER_ROUTE_NAME",
        columnNames = {"ROUTE_ID", "NAME"}))
@Cacheable
@Cache(usage = CacheConcurrencyStrategy.READ_WRITE)
public class SiteHeader {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ROUTE_ID", nullable = false)
    private RelayRoute route;

    @Column(name = "NAME", nullable = false, length = 256)
    private String name;

    /** Text sent as is, with {@code $remote_addr}, {@code $host} and {@code $scheme} replaced. */
    @Column(name = "HEADER_VALUE", nullable = false, length = 512)
    private String value;
}
