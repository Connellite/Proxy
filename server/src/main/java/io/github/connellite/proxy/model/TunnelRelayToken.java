package io.github.connellite.proxy.model;

#if SPRING_BOOT_3
import jakarta.persistence.Cacheable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
#else
import javax.persistence.Cacheable;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;
#endif
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Cache;
import org.hibernate.annotations.CacheConcurrencyStrategy;

/** One secret a station may present. An empty table admits nobody. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "TUNNEL_RELAY_TOKEN", uniqueConstraints = @UniqueConstraint(name = "UK_TUNNEL_RELAY_TOKEN", columnNames = "TOKEN"))
@Cacheable
@Cache(usage = CacheConcurrencyStrategy.READ_WRITE)
public class TunnelRelayToken {

    public static final int DESCRIPTION_MAX = 256;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    @Column(name = "TOKEN", nullable = false, length = 64)
    private String token;

    @Column(name = "DESCRIPTION", nullable = false, length = 256)
    private String description = "";
}
