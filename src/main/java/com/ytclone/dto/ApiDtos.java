package com.ytclone.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class ApiDtos {

    private ApiDtos() {}

    public record RegisterRequest(
            @NotBlank @Size(min = 3, max = 50) String username,
            @NotBlank @Email @Size(max = 120) String email,
            @NotBlank @Size(min = 6, max = 100) String password,
            @Size(max = 100) String displayName
    ) {}

    public record LoginRequest(
            @NotBlank String usernameOrEmail,
            @NotBlank String password
    ) {}

    public record UserDto(
            Long id,
            String username,
            String email,
            String displayName,
            String avatarColor,
            String description,
            long subscriberCount,
            Instant createdAt
    ) {}

    public record AuthResponse(
            String token,
            UserDto user
    ) {}

    public record VideoSummaryDto(
            Long id,
            String title,
            String description,
            String category,
            String streamUrl,
            String thumbnailUrl,
            String storageType,
            String lobDirectory,
            long lobFileSize,
            int durationSeconds,
            long viewsCount,
            long likesCount,
            Long channelId,
            String channelName,
            String channelUsername,
            String channelAvatarColor,
            Instant createdAt
    ) {}

    public record VideoDetailDto(
            Long id,
            String title,
            String description,
            String category,
            String streamUrl,
            String thumbnailUrl,
            String storageType,
            String lobDirectory,
            long lobFileSize,
            int durationSeconds,
            long viewsCount,
            long likesCount,
            long dislikesCount,
            String userReaction,
            Long channelId,
            String channelName,
            String channelUsername,
            String channelAvatarColor,
            long channelSubscribers,
            boolean subscribed,
            boolean owner,
            long commentCount,
            Instant createdAt
    ) {}

    public record ReactionRequest(
            @NotBlank String type
    ) {}

    public record UpdateVideoRequest(
            @NotBlank @Size(max = 200) String title,
            String description,
            @Size(max = 50) String category,
            Integer durationSeconds,
            String externalVideoUrl
    ) {}

    public record UpdateChannelRequest(
            @NotBlank @Size(max = 100) String displayName,
            @Size(max = 1000) String description
    ) {}

    public record ReactionResponse(
            long likesCount,
            long dislikesCount,
            String userReaction
    ) {}

    public record CommentRequest(
            @NotBlank @Size(max = 2000) String content
    ) {}

    public record CommentDto(
            Long id,
            Long videoId,
            Long userId,
            String username,
            String displayName,
            String avatarColor,
            String content,
            boolean owner,
            Instant createdAt
    ) {}

    public record SubscribeResponse(
            boolean subscribed,
            long subscriberCount
    ) {}

    public record ChannelDto(
            Long id,
            String username,
            String displayName,
            String avatarColor,
            String description,
            long subscriberCount,
            boolean subscribed,
            boolean owner,
            Instant createdAt,
            List<VideoSummaryDto> videos
    ) {}

    public record SubscribedChannelDto(
            Long id,
            String username,
            String displayName,
            String avatarColor
    ) {}

    public record ExternalLobInfoDto(
            Long videoId,
            String title,
            String storageType,
            boolean oracleBfileActive,
            String directoryAlias,
            String fileName,
            boolean fileExists,
            long fileSizeBytes
    ) {}
}
