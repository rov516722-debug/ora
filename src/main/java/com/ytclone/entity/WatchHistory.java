package com.ytclone.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(
    name = "WATCH_HISTORY",
    uniqueConstraints = @UniqueConstraint(name = "UK_HISTORY_USER_VIDEO", columnNames = {"USER_ID", "VIDEO_ID"})
)
public class WatchHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "USER_ID", nullable = false)
    private UserAccount user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "VIDEO_ID", nullable = false)
    private Video video;

    @Column(name = "WATCHED_AT", nullable = false)
    private Instant watchedAt;

    @PrePersist
    protected void onCreate() {
        if (watchedAt == null) {
            watchedAt = Instant.now();
        }
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public UserAccount getUser() { return user; }
    public void setUser(UserAccount user) { this.user = user; }

    public Video getVideo() { return video; }
    public void setVideo(Video video) { this.video = video; }

    public Instant getWatchedAt() { return watchedAt; }
    public void setWatchedAt(Instant watchedAt) { this.watchedAt = watchedAt; }
}
