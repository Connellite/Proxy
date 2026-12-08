package io.github.connellite.proxy.model;

#if SPRING_BOOT_3
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
#else
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;
#endif
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** A station that has completed a hello. Online state lives in the relay, not in this row. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "STATION")
public class TunnelStation {

    @Id
    @Column(name = "STATION_UUID", nullable = false, length = 36)
    private String uuid;

    @Column(name = "FIRST_SEEN", nullable = false)
    private Instant firstSeen;

    @Column(name = "LAST_SEEN", nullable = false)
    private Instant lastSeen;
}
