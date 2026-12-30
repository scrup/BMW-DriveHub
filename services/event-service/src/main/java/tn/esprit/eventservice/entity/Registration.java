package tn.esprit.eventservice.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.proxy.HibernateProxy;
import tn.esprit.eventservice.enums.RegistrationStatus;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "registrations", uniqueConstraints = @UniqueConstraint(name = "uk_registrations_event_user", columnNames = {
                "event_id", "user_id" }))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = { "event", "ticket" })
public class Registration {

        @Id
        @GeneratedValue(strategy = GenerationType.UUID)
        @Column(name = "id", nullable = false, updatable = false)
        private UUID id;

        @Column(name = "user_id", nullable = false, length = 64)
        private String userId;

        @Column(name = "registered_at", nullable = false)
        private Instant registeredAt;

        @Enumerated(EnumType.STRING)
        @Column(name = "status", nullable = false, length = 20)
        @Builder.Default
        private RegistrationStatus status = RegistrationStatus.CONFIRMED;

        @ManyToOne(fetch = FetchType.LAZY, optional = false)
        @JoinColumn(name = "event_id", nullable = false, foreignKey = @ForeignKey(name = "fk_registrations_event"))
        private Event event;

        @OneToOne(mappedBy = "registration", cascade = { CascadeType.PERSIST,
                        CascadeType.MERGE }, fetch = FetchType.LAZY)
        private Ticket ticket;

        @PrePersist
        protected void onCreate() {
                if (this.registeredAt == null) {
                        this.registeredAt = Instant.now();
                }
                if (this.status == null) {
                        this.status = RegistrationStatus.CONFIRMED;
                }
        }

        @Override
        public final boolean equals(Object o) {
                if (this == o)
                        return true;
                if (o == null)
                        return false;
                Class<?> oEffectiveClass = o instanceof HibernateProxy proxy
                                ? proxy.getHibernateLazyInitializer().getPersistentClass()
                                : o.getClass();
                Class<?> thisEffectiveClass = this instanceof HibernateProxy proxy
                                ? proxy.getHibernateLazyInitializer().getPersistentClass()
                                : this.getClass();
                if (thisEffectiveClass != oEffectiveClass)
                        return false;
                Registration other = (Registration) o;
                Object thisId = this instanceof HibernateProxy proxy
                                ? proxy.getHibernateLazyInitializer().getIdentifier()
                                : this.id;
                Object otherId = other instanceof HibernateProxy proxy
                                ? proxy.getHibernateLazyInitializer().getIdentifier()
                                : other.id;
                return thisId != null && Objects.equals(thisId, otherId);
        }

        @Override
        public final int hashCode() {
                return this instanceof HibernateProxy proxy
                                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode()
                                : this.getClass().hashCode();
        }
}
