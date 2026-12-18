package com.ytclone.service;

import com.ytclone.dto.ApiDtos.*;
import com.ytclone.entity.*;
import com.ytclone.entity.VideoReaction.ReactionType;
import com.ytclone.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
public class VideoService {

    private final VideoRepository videoRepository;
    private final VideoReactionRepository reactionRepository;
    private final CommentRepository commentRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final WatchHistoryRepository watchHistoryRepository;
    private final FileStorageService fileStorageService;
    private final OracleExternalLobService externalLobService;

    public VideoService(
            VideoRepository videoRepository,
            VideoReactionRepository reactionRepository,
            CommentRepository commentRepository,
            SubscriptionRepository subscriptionRepository,
            WatchHistoryRepository watchHistoryRepository,
            FileStorageService fileStorageService,
            OracleExternalLobService externalLobService
    ) {
        this.videoRepository = videoRepository;
        this.reactionRepository = reactionRepository;
        this.commentRepository = commentRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.watchHistoryRepository = watchHistoryRepository;
        this.fileStorageService = fileStorageService;
        this.externalLobService = externalLobService;
    }

    @Transactional(readOnly = true)
    public List<VideoSummaryDto> listVideos(String query, String category, String sort) {
        List<Video> videos;
        if (query != null && !query.isBlank()) {
            videos = videoRepository.searchWithChannel(query.trim());
        } else if (category != null && !category.isBlank() && !"All".equalsIgnoreCase(category.trim())) {
            videos = videoRepository.findByCategoryWithChannel(category.trim());
        } else if ("popular".equalsIgnoreCase(sort)) {
            videos = videoRepository.findAllWithChannelOrderByViewsDesc();
        } else {
            videos = videoRepository.findAllWithChannelOrderByCreatedAtDesc();
        }
        return videos.stream().map(this::toSummary).toList();
    }

    @Transactional
    public VideoDetailDto getVideoDetail(Long videoId, UserAccount currentUser, boolean recordView) {
        Video video = videoRepository.findByIdWithChannel(videoId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Video not found"));

        if (recordView) {
            videoRepository.incrementViews(videoId);
            video.setViewsCount(video.getViewsCount() + 1);
            if (currentUser != null) {
                WatchHistory history = watchHistoryRepository
                        .findByUserIdAndVideoId(currentUser.getId(), videoId)
                        .orElseGet(() -> {
                            WatchHistory h = new WatchHistory();
                            h.setUser(currentUser);
                            h.setVideo(video);
                            return h;
                        });
                history.setWatchedAt(Instant.now());
                watchHistoryRepository.save(history);
            }
        }

        long likes = reactionRepository.countByVideoIdAndReactionType(videoId, ReactionType.LIKE);
        long dislikes = reactionRepository.countByVideoIdAndReactionType(videoId, ReactionType.DISLIKE);
        String userReaction = null;
        boolean subscribed = false;
        boolean owner = false;

        if (currentUser != null) {
            userReaction = reactionRepository.findByVideoIdAndUserId(videoId, currentUser.getId())
                    .map(r -> r.getReactionType().name())
                    .orElse(null);
            subscribed = subscriptionRepository.existsBySubscriberIdAndChannelId(
                    currentUser.getId(), video.getChannel().getId()
            );
            owner = video.getChannel().getId().equals(currentUser.getId());
        }

        long channelSubs = subscriptionRepository.countByChannelId(video.getChannel().getId());
        long commentCount = commentRepository.countByVideoId(videoId);

        return new VideoDetailDto(
                video.getId(),
                video.getTitle(),
                video.getDescription(),
                video.getCategory(),
                resolveStreamUrl(video),
                resolveThumbnailUrl(video),
                video.getStorageType(),
                video.getLobDirectory(),
                video.getLobFileSize(),
                video.getDurationSeconds(),
                video.getViewsCount(),
                likes,
                dislikes,
                userReaction,
                video.getChannel().getId(),
                video.getChannel().getDisplayName(),
                video.getChannel().getUsername(),
                video.getChannel().getAvatarColor(),
                channelSubs,
                subscribed,
                owner,
                commentCount,
                video.getCreatedAt()
        );
    }

    @Transactional
    public VideoSummaryDto uploadVideo(
            UserAccount uploader,
            String title,
            String description,
            String category,
            Integer durationSeconds,
            MultipartFile videoFile,
            MultipartFile thumbnailFile,
            String externalVideoUrl
    ) {
        if (title == null || title.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Video title is required");
        }

        Video video = new Video();
        video.setTitle(title.trim());
        video.setDescription(description != null ? description.trim() : "");
        video.setCategory((category != null && !category.isBlank()) ? category.trim() : "General");
        video.setDurationSeconds(durationSeconds != null && durationSeconds >= 0 ? durationSeconds : 0);
        video.setChannel(uploader);

        String storedVideoName = null;
        String storedThumbName = null;

        if (videoFile != null && !videoFile.isEmpty()) {
            storedVideoName = fileStorageService.storeVideo(videoFile);
            video.setVideoSource(storedVideoName);
            video.setLocalFile(true);
            video.setStorageType("ORACLE_BFILE");
            video.setLobDirectory(OracleExternalLobService.VIDEOS_DIR_ALIAS);
            video.setLobFileSize(videoFile.getSize());
        } else if (externalVideoUrl != null && !externalVideoUrl.isBlank()) {
            String normalizedUrl = normalizeExternalUrl(externalVideoUrl);
            video.setVideoSource(normalizedUrl);
            video.setLocalFile(false);
            video.setStorageType("EXTERNAL_URL");
            video.setLobDirectory(null);
            video.setLobFileSize(0L);
            String ytId = extractYoutubeId(normalizedUrl);
            if (ytId != null) {
                if (thumbnailFile == null || thumbnailFile.isEmpty()) {
                    video.setThumbnailSource("https://img.youtube.com/vi/" + ytId + "/hqdefault.jpg");
                }
                if (video.getDurationSeconds() <= 0) {
                    video.setDurationSeconds(fetchYoutubeDurationSeconds(ytId));
                }
            }
        } else {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Please upload a video file or provide a video URL");
        }

        if (thumbnailFile != null && !thumbnailFile.isEmpty()) {
            storedThumbName = fileStorageService.storeThumbnail(thumbnailFile);
            video.setThumbnailSource("local:" + storedThumbName);
        }

        video = videoRepository.save(video);
        videoRepository.flush();

        // Bind Oracle External LOB (BFILE) locators via BFILENAME() when connected to Oracle DB
        if (storedVideoName != null) {
            externalLobService.attachVideoBfile(video.getId(), storedVideoName);
        }
        if (storedThumbName != null) {
            externalLobService.attachThumbnailBfile(video.getId(), storedThumbName);
        }

        return toSummary(video);
    }

    @Transactional
    public VideoSummaryDto updateVideo(Long videoId, UserAccount currentUser, UpdateVideoRequest req) {
        Video video = videoRepository.findByIdWithChannel(videoId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Video not found"));
        if (!video.getChannel().getId().equals(currentUser.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only edit your own videos");
        }

        video.setTitle(req.title().trim());
        video.setDescription(req.description() != null ? req.description().trim() : "");
        if (req.category() != null && !req.category().isBlank()) {
            video.setCategory(req.category().trim());
        }
        if (req.durationSeconds() != null && req.durationSeconds() >= 0) {
            video.setDurationSeconds(req.durationSeconds());
        }
        if (!video.isLocalFile() && req.externalVideoUrl() != null && !req.externalVideoUrl().isBlank()) {
            String normalizedUrl = normalizeExternalUrl(req.externalVideoUrl());
            video.setVideoSource(normalizedUrl);
            String ytId = extractYoutubeId(normalizedUrl);
            if (ytId != null) {
                if (video.getThumbnailSource() == null || !video.getThumbnailSource().startsWith("local:")) {
                    video.setThumbnailSource("https://img.youtube.com/vi/" + ytId + "/hqdefault.jpg");
                }
                if (video.getDurationSeconds() <= 0) {
                    video.setDurationSeconds(fetchYoutubeDurationSeconds(ytId));
                }
            }
        }

        video = videoRepository.save(video);
        return toSummary(video);
    }

    @Transactional
    public void deleteVideo(Long videoId, UserAccount currentUser) {
        Video video = videoRepository.findByIdWithChannel(videoId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Video not found"));
        if (!video.getChannel().getId().equals(currentUser.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only delete your own videos");
        }
        reactionRepository.deleteByVideoId(videoId);
        commentRepository.deleteByVideoId(videoId);
        watchHistoryRepository.deleteByVideoId(videoId);
        videoRepository.delete(video);
        videoRepository.flush();

        if (video.isLocalFile()) {
            fileStorageService.deleteQuietly(fileStorageService.resolveVideo(video.getVideoSource()));
        }
        if (video.getThumbnailSource() != null && video.getThumbnailSource().startsWith("local:")) {
            fileStorageService.deleteQuietly(
                    fileStorageService.resolveThumbnail(video.getThumbnailSource().substring(6))
            );
        }
    }

    @Transactional(readOnly = true)
    public Video findEntity(Long videoId) {
        return videoRepository.findById(videoId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Video not found"));
    }

    @Transactional
    public ReactionResponse toggleReaction(Long videoId, UserAccount currentUser, String rawType) {
        Video video = findEntity(videoId);
        ReactionType requested;
        try {
            requested = ReactionType.valueOf(rawType.trim().toUpperCase());
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Reaction type must be LIKE or DISLIKE");
        }

        Optional<VideoReaction> existing = reactionRepository.findByVideoIdAndUserId(videoId, currentUser.getId());
        String resultReaction;
        if (existing.isPresent()) {
            VideoReaction reaction = existing.get();
            if (reaction.getReactionType() == requested) {
                reactionRepository.delete(reaction);
                resultReaction = null;
            } else {
                reaction.setReactionType(requested);
                reactionRepository.save(reaction);
                resultReaction = requested.name();
            }
        } else {
            VideoReaction reaction = new VideoReaction();
            reaction.setVideo(video);
            reaction.setUser(currentUser);
            reaction.setReactionType(requested);
            reactionRepository.save(reaction);
            resultReaction = requested.name();
        }

        long likes = reactionRepository.countByVideoIdAndReactionType(videoId, ReactionType.LIKE);
        long dislikes = reactionRepository.countByVideoIdAndReactionType(videoId, ReactionType.DISLIKE);
        return new ReactionResponse(likes, dislikes, resultReaction);
    }

    @Transactional(readOnly = true)
    public List<CommentDto> getComments(Long videoId, UserAccount currentUser) {
        return commentRepository.findByVideoIdWithUserOrderByCreatedAtDesc(videoId).stream()
                .map(c -> toCommentDto(c, currentUser))
                .toList();
    }

    @Transactional
    public CommentDto addComment(Long videoId, UserAccount currentUser, String content) {
        Video video = findEntity(videoId);
        Comment comment = new Comment();
        comment.setVideo(video);
        comment.setUser(currentUser);
        comment.setContent(content.trim());
        comment = commentRepository.save(comment);
        return toCommentDto(comment, currentUser);
    }

    @Transactional
    public void deleteComment(Long commentId, UserAccount currentUser) {
        Comment comment = commentRepository.findById(commentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Comment not found"));
        if (!comment.getUser().getId().equals(currentUser.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only delete your own comments");
        }
        commentRepository.delete(comment);
    }

    @Transactional(readOnly = true)
    public ExternalLobInfoDto getExternalLobInfo(Long videoId) {
        Video video = findEntity(videoId);
        return externalLobService.inspectVideoLob(video);
    }

    @Transactional(readOnly = true)
    public List<VideoSummaryDto> getWatchHistory(UserAccount currentUser) {
        return watchHistoryRepository.findByUserIdWithVideoOrderByWatchedAtDesc(currentUser.getId())
                .stream()
                .map(h -> toSummary(h.getVideo()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<VideoSummaryDto> getLikedVideos(UserAccount currentUser) {
        return reactionRepository.findByUserIdAndReactionTypeWithVideo(currentUser.getId(), ReactionType.LIKE)
                .stream()
                .map(r -> toSummary(r.getVideo()))
                .toList();
    }

    public VideoSummaryDto toSummary(Video video) {
        long likes = reactionRepository.countByVideoIdAndReactionType(video.getId(), ReactionType.LIKE);
        return new VideoSummaryDto(
                video.getId(),
                video.getTitle(),
                video.getDescription(),
                video.getCategory(),
                resolveStreamUrl(video),
                resolveThumbnailUrl(video),
                video.getStorageType(),
                video.getLobDirectory(),
                video.getLobFileSize(),
                video.getDurationSeconds(),
                video.getViewsCount(),
                likes,
                video.getChannel().getId(),
                video.getChannel().getDisplayName(),
                video.getChannel().getUsername(),
                video.getChannel().getAvatarColor(),
                video.getCreatedAt()
        );
    }

    private CommentDto toCommentDto(Comment comment, UserAccount currentUser) {
        boolean owner = currentUser != null && comment.getUser().getId().equals(currentUser.getId());
        return new CommentDto(
                comment.getId(),
                comment.getVideo().getId(),
                comment.getUser().getId(),
                comment.getUser().getUsername(),
                comment.getUser().getDisplayName(),
                comment.getUser().getAvatarColor(),
                comment.getContent(),
                owner,
                comment.getCreatedAt()
        );
    }

    private String resolveStreamUrl(Video video) {
        return video.isLocalFile() ? "/api/videos/" + video.getId() + "/stream" : video.getVideoSource();
    }

    private String resolveThumbnailUrl(Video video) {
        if (video.getThumbnailSource() == null || video.getThumbnailSource().isBlank()) {
            return "/api/videos/" + video.getId() + "/thumbnail";
        }
        if (video.getThumbnailSource().startsWith("local:")) {
            return "/api/videos/" + video.getId() + "/thumbnail";
        }
        return video.getThumbnailSource();
    }

    private String normalizeExternalUrl(String raw) {
        String trimmed = raw.trim();
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            trimmed = "https://" + trimmed;
        }
        return trimmed;
    }

    private String extractYoutubeId(String url) {
        if (url == null) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(
                "(?:youtube\\.com/(?:watch\\?.*v=|embed/|shorts/)|youtu\\.be/)([A-Za-z0-9_-]{11})"
        ).matcher(url);
        return m.find() ? m.group(1) : null;
    }

    public java.util.Map<String, Object> resolveUrlMetadata(String rawUrl) {
        String normalized = normalizeExternalUrl(rawUrl);
        String ytId = extractYoutubeId(normalized);
        int duration = 0;
        String title = "";
        String thumbnailUrl = "";
        if (ytId != null) {
            duration = fetchYoutubeDurationSeconds(ytId);
            thumbnailUrl = "https://img.youtube.com/vi/" + ytId + "/hqdefault.jpg";
            title = fetchYoutubeTitle(ytId);
        }
        return java.util.Map.of(
                "durationSeconds", duration,
                "title", title,
                "thumbnailUrl", thumbnailUrl
        );
    }

    private int fetchYoutubeDurationSeconds(String ytId) {
        try {
            java.net.http.HttpClient client = java.net.http.HttpClient.newBuilder()
                    .connectTimeout(java.time.Duration.ofSeconds(4))
                    .followRedirects(java.net.http.HttpClient.Redirect.NORMAL)
                    .build();
            java.net.http.HttpRequest req = java.net.http.HttpRequest.newBuilder()
                    .uri(java.net.URI.create("https://www.youtube.com/watch?v=" + ytId + "&hl=en"))
                    .timeout(java.time.Duration.ofSeconds(5))
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36")
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .header("Cookie", "CONSENT=YES+cb.20210328-17-p0.en+FX+667")
                    .GET()
                    .build();
            java.net.http.HttpResponse<String> res = client.send(req, java.net.http.HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() == 200 && res.body() != null) {
                String body = res.body();
                java.util.regex.Matcher m1 = java.util.regex.Pattern
                        .compile("\"lengthSeconds\":\"(\\d+)\"")
                        .matcher(body);
                if (m1.find()) {
                    int sec = Integer.parseInt(m1.group(1));
                    if (sec > 0) return sec;
                }
                java.util.regex.Matcher m2 = java.util.regex.Pattern
                        .compile("itemprop=\"duration\"\\s+content=\"(PT[^\"]+)\"")
                        .matcher(body);
                if (m2.find()) {
                    long sec = java.time.Duration.parse(m2.group(1)).getSeconds();
                    if (sec > 0) return (int) sec;
                }
                java.util.regex.Matcher m3 = java.util.regex.Pattern
                        .compile("\"approxDurationMs\":\"(\\d+)\"")
                        .matcher(body);
                if (m3.find()) {
                    long sec = Long.parseLong(m3.group(1)) / 1000L;
                    if (sec > 0) return (int) sec;
                }
            }
        } catch (Exception ignored) {
        }
        return 0;
    }

    private String fetchYoutubeTitle(String ytId) {
        try {
            java.net.http.HttpClient client = java.net.http.HttpClient.newBuilder()
                    .connectTimeout(java.time.Duration.ofSeconds(3))
                    .build();
            java.net.http.HttpRequest req = java.net.http.HttpRequest.newBuilder()
                    .uri(java.net.URI.create("https://www.youtube.com/oembed?url=https://www.youtube.com/watch?v=" + ytId + "&format=json"))
                    .timeout(java.time.Duration.ofSeconds(4))
                    .GET()
                    .build();
            java.net.http.HttpResponse<String> res = client.send(req, java.net.http.HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() == 200 && res.body() != null) {
                java.util.regex.Matcher m = java.util.regex.Pattern
                        .compile("\"title\":\"((?:\\\\.|[^\"])*)\"")
                        .matcher(res.body());
                if (m.find()) {
                    return m.group(1).replace("\\\"", "\"").replace("\\\\", "\\");
                }
            }
        } catch (Exception ignored) {
        }
        return "";
    }
}
