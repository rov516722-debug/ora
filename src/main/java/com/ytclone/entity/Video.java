package com.ytclone.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "VIDEOS")
public class Video {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "TITLE", nullable = false, length = 200)
    private String title;

    @Lob
    @Column(name = "DESCRIPTION")
    private String description;

    @Column(name = "CATEGORY", nullable = false, length = 50)
    private String category = "General";

    @Column(name = "VIDEO_SOURCE", nullable = false, length = 1000)
    private String videoSource;

    @Column(name = "IS_LOCAL_FILE", nullable = false)
    private boolean localFile;

    @Column(name = "STORAGE_TYPE", nullable = false, length = 30)
    private String storageType = "EXTERNAL_URL";

    @Column(name = "LOB_DIRECTORY", length = 100)
    private String lobDirectory;

    @Column(name = "LOB_FILE_SIZE", nullable = false)
    private long lobFileSize;

    @Column(name = "THUMBNAIL_SOURCE", length = 1000)
    private String thumbnailSource;

    @Column(name = "DURATION_SECONDS", nullable = false)
    private int durationSeconds;

    @Column(name = "VIEWS_COUNT", nullable = false)
    private long viewsCount;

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
        if (category == null || category.isBlank()) {
            category = "General";
        }
        if (storageType == null || storageType.isBlank()) {
            storageType = localFile ? "ORACLE_BFILE" : "EXTERNAL_URL";
        }
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public String getVideoSource() { return videoSource; }
    public void setVideoSource(String videoSource) { this.videoSource = videoSource; }

    public boolean isLocalFile() { return localFile; }
    public void setLocalFile(boolean localFile) { this.localFile = localFile; }

    public String getStorageType() { return storageType; }
    public void setStorageType(String storageType) { this.storageType = storageType; }

    public String getLobDirectory() { return lobDirectory; }
    public void setLobDirectory(String lobDirectory) { this.lobDirectory = lobDirectory; }

    public long getLobFileSize() { return lobFileSize; }
    public void setLobFileSize(long lobFileSize) { this.lobFileSize = lobFileSize; }

    public String getThumbnailSource() { return thumbnailSource; }
    public void setThumbnailSource(String thumbnailSource) { this.thumbnailSource = thumbnailSource; }

    public int getDurationSeconds() { return durationSeconds; }
    public void setDurationSeconds(int durationSeconds) { this.durationSeconds = durationSeconds; }

    public long getViewsCount() { return viewsCount; }
    public void setViewsCount(long viewsCount) { this.viewsCount = viewsCount; }

    public UserAccount getChannel() { return channel; }
    public void setChannel(UserAccount channel) { this.channel = channel; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
