package io.github.connellite.proxy.model;

#if SPRING_BOOT_3
import jakarta.persistence.Cacheable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
#else
import javax.persistence.Cacheable;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.Lob;
import javax.persistence.OneToOne;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;
import org.hibernate.annotations.Type;
#endif
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Cache;
import org.hibernate.annotations.CacheConcurrencyStrategy;

/**
 * Certificate of one published site. PEM text and a file path are not set together.
 * An ACME certificate is stored as the paths of the issued files.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "SITE_CERTIFICATE", uniqueConstraints = @UniqueConstraint(
        name = "UK_SITE_CERTIFICATE_ROUTE",
        columnNames = "ROUTE_ID"))
@Cacheable
@Cache(usage = CacheConcurrencyStrategy.READ_WRITE)
public class SiteCertificate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ROUTE_ID", nullable = false)
    private RelayRoute route;

    @Enumerated(EnumType.STRING)
    @Column(name = "SOURCE", nullable = false, length = 16)
    private SiteCertificateSource source = SiteCertificateSource.MANUAL;

    @Lob
#if SPRING_BOOT_3
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
#else
    @Type(type = "org.hibernate.type.TextType")
#endif
    @Column(name = "CERTIFICATE_CHAIN")
    private String certificateChain;

    @Column(name = "CERTIFICATE_PATH", length = 1024)
    private String certificatePath;

    @Lob
#if SPRING_BOOT_3
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
#else
    @Type(type = "org.hibernate.type.TextType")
#endif
    @Column(name = "PRIVATE_KEY")
    private String privateKey;

    @Column(name = "PRIVATE_KEY_PATH", length = 1024)
    private String privateKeyPath;

    /** Optional subject fields of a self-signed certificate; the common name is the site name. */
    @Column(name = "SUBJECT_COUNTRY", length = 2)
    private String subjectCountry;

    @Column(name = "SUBJECT_STATE", length = 64)
    private String subjectState;

    @Column(name = "SUBJECT_LOCALITY", length = 64)
    private String subjectLocality;

    @Column(name = "SUBJECT_ORGANIZATION", length = 64)
    private String subjectOrganization;

    @Column(name = "SUBJECT_UNIT", length = 64)
    private String subjectUnit;

    @Column(name = "SUBJECT_EMAIL", length = 128)
    private String subjectEmail;
}
