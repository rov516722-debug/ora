package com.ytclone.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(
    name = "SUBSCRIPTIONS",
    uniqueConstraints = @UniqueConstraint(name = "UK_SUB_PAIR", columnNames = {"SUBSCRIBER_ID", "CHANNEL_ID"})
)
public class Subscription {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "SUBSCRIBER_ID", nullable = false)
    private UserAccount subscriber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "CHANNEL_ID", nullable = false)
    private UserAccount channel;

    @Column(name = "CREATED_AT", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public UserAccount getSubscriber() { return subscriber; }
    public void setSubscriber(UserAccount subscriber) { this.subscriber = subscriber; }

    public UserAccount getChannel() { return channel; }
    public void setChannel(UserAccount channel) { this.channel = channel; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
