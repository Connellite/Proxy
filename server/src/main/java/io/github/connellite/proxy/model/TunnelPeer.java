package io.github.connellite.proxy.model;

#if SPRING_BOOT_3
import jakarta.persistence.Cacheable;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.type.TrueFalseConverter;
#else
import javax.persistence.Cacheable;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;
import org.hibernate.annotations.Type;
#endif
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Cache;
import org.hibernate.annotations.CacheConcurrencyStrategy;
import org.hibernate.annotations.ColumnDefault;

/** A remote station UUID saved on this installation. At most one row is marked automatic. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "TUNNEL_PEER", uniqueConstraints = @UniqueConstraint(name = "UK_TUNNEL_PEER_UUID", columnNames = "PEER_UUID"))
@Cacheable
@Cache(usage = CacheConcurrencyStrategy.READ_WRITE)
public class TunnelPeer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    @Column(name = "PEER_UUID", nullable = false, length = 36)
    private String peerUuid;

    /** Password of the remote station. Empty does not connect. */
    @Column(name = "PASSWORD", length = 128)
    private String password = "";

    @Column(name = "AUTO_CONNECT", nullable = false)
    @ColumnDefault("'F'")
#if SPRING_BOOT_3
    @Convert(converter = TrueFalseConverter.class)
#else
    @Type(type = "true_false")
#endif
    private boolean autoConnect;
}
