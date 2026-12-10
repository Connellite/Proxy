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

/** One TCP forward. This station listens locally and names the address the other station dials. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "TUNNEL_FORWARD", uniqueConstraints = @UniqueConstraint(name = "UK_TUNNEL_FORWARD_PORT", columnNames = "LISTEN_PORT"))
@Cacheable
@Cache(usage = CacheConcurrencyStrategy.READ_WRITE)
public class TunnelForward {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    @Column(name = "LABEL", nullable = false, length = 256)
    private String label = "";

    @Column(name = "LISTEN_HOST", nullable = false, length = 255)
    private String listenHost;

    @Column(name = "LISTEN_PORT", nullable = false)
    private int listenPort;

    @Column(name = "TARGET_HOST", nullable = false, length = 255)
    private String targetHost;

    @Column(name = "TARGET_PORT", nullable = false)
    private int targetPort;
}
