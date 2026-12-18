package io.github.connellite.proxy.model;

#if SPRING_BOOT_3
import jakarta.persistence.Cacheable;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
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
import javax.persistence.PrePersist;
import javax.persistence.PreUpdate;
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

import java.time.Instant;

/**
 * Directory group imported from AD. Membership is not stored: it is read from AD on each domain login.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "PROXY_GROUPS", uniqueConstraints = @UniqueConstraint(
        name = "UK_PROXY_GROUPS_EXTERNAL_NAME",
        columnNames = {"EXTERNAL_NAME"}))
@Cacheable
@Cache(usage = CacheConcurrencyStrategy.READ_WRITE)
public class ProxyGroup {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    @Column(name = "NAME", nullable = false, length = 256)
    private String name;

    /**
     * Group objectSid ({@code S-1-5-21-…}).
     */
    @Column(name = "EXTERNAL_NAME", nullable = false, length = 256)
    private String externalName;

    /**
     * Members may sign in to the SSH proxy with Kerberos.
     */
    @Column(name = "SSH_ACCESS", nullable = false)
    @ColumnDefault("'F'")
#if SPRING_BOOT_3
    @Convert(converter = TrueFalseConverter.class)
#else
    @Type(type = "true_false")
#endif
    private boolean sshAccess = false;

    /**
     * Reserved for admin-UI sign-in by group. Stored only.
     */
    @Column(name = "UI_ACCESS", nullable = false)
    @ColumnDefault("'F'")
#if SPRING_BOOT_3
    @Convert(converter = TrueFalseConverter.class)
#else
    @Type(type = "true_false")
#endif
    private boolean uiAccess = false;

    @Column(name = "SFTP_ROOT_PATH", length = 1024)
    private String sftpRootPath;

    @Column(name = "SFTP_READ_ONLY", nullable = false)
    @ColumnDefault("'F'")
#if SPRING_BOOT_3
    @Convert(converter = TrueFalseConverter.class)
#else
    @Type(type = "true_false")
#endif
    private boolean sftpReadOnly;

    @Column(name = "SFTP_PRIORITY", nullable = false)
    @ColumnDefault("0")
    private int sftpPriority;

    @Column(name = "CREATED_AT", nullable = false)
    @ColumnDefault("CURRENT_TIMESTAMP")
    private Instant createdAt;

    @Column(name = "UPDATED_AT", nullable = false)
    @ColumnDefault("CURRENT_TIMESTAMP")
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
