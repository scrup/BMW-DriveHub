package tn.esprit.eventservice.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.proxy.HibernateProxy;
import tn.esprit.eventservice.enums.FeedbackStatus;
import tn.esprit.eventservice.enums.SentimentType;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(
        name = "event_feedback",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_event_feedback_registration",
                columnNames = {"registration_id"}
        ),
        indexes = {
                @Index(name = "idx_event_feedback_status", columnList = "status"),
                @Index(name = "idx_event_feedback_sentiment", columnList = "sentiment"),
                @Index(name = "idx_event_feedback_created_at", columnList = "created_at")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = {"registration"})
public class EventFeedback {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "registration_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_event_feedback_registration")
    )
    private Registration registration;

    @Column(name = "overall_rating", nullable = false)
    private Integer overallRating;

    @Column(name = "organization_rating", nullable = false)
    private Integer organizationRating;

    @Column(name = "activities_rating", nullable = false)
    private Integer activitiesRating;

    @Column(name = "venue_rating", nullable = false)
    private Integer venueRating;

    @Column(name = "staff_rating", nullable = false)
    private Integer staffRating;

    @Column(name = "comment", length = 2000)
    private String comment;

    @Enumerated(EnumType.STRING)
    @Column(name = "sentiment", nullable = false, length = 20)
    @Builder.Default
    private SentimentType sentiment = SentimentType.UNKNOWN;

    @Column(name = "sentiment_score")
    private Double sentimentScore;

    @Column(name = "sentiment_method", length = 40)
    private String sentimentMethod;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private FeedbackStatus status = FeedbackStatus.PUBLISHED;

    @Column(name = "admin_reply", length = 2000)
    private String adminReply;

    @Column(name = "replied_by", length = 64)
    private String repliedBy;

    @Column(name = "replied_at")
    private Instant repliedAt;

    @Column(name = "moderation_reason", length = 500)
    private String moderationReason;

    @Column(name = "moderated_by", length = 64)
    private String moderatedBy;

    @Column(name = "moderated_at")
    private Instant moderatedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        if (this.updatedAt == null) {
            this.updatedAt = now;
        }
        if (this.sentiment == null) {
            this.sentiment = SentimentType.UNKNOWN;
        }
        if (this.status == null) {
            this.status = FeedbackStatus.PUBLISHED;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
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
        EventFeedback other = (EventFeedback) o;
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
