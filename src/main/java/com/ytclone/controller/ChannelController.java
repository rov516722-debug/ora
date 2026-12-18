package com.ytclone.controller;

import com.ytclone.dto.ApiDtos.ChannelDto;
import com.ytclone.dto.ApiDtos.SubscribeResponse;
import com.ytclone.dto.ApiDtos.SubscribedChannelDto;
import com.ytclone.dto.ApiDtos.UpdateChannelRequest;
import com.ytclone.dto.ApiDtos.VideoSummaryDto;
import com.ytclone.entity.UserAccount;
import com.ytclone.service.ChannelService;
import com.ytclone.service.VideoService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
public class ChannelController {

    private final ChannelService channelService;
    private final VideoService videoService;

    public ChannelController(ChannelService channelService, VideoService videoService) {
        this.channelService = channelService;
        this.videoService = videoService;
    }

    @GetMapping("/channels/{id}")
    public ChannelDto getChannel(
            @PathVariable Long id,
            @AuthenticationPrincipal UserAccount currentUser
    ) {
        return channelService.getChannel(id, currentUser);
    }

    @PutMapping("/channels/me")
    public ChannelDto updateMyChannel(
            @Valid @RequestBody UpdateChannelRequest request,
            @AuthenticationPrincipal UserAccount currentUser
    ) {
        return channelService.updateMyChannel(currentUser, request);
    }

    @PostMapping("/channels/{id}/subscribe")
    public SubscribeResponse toggleSubscribe(
            @PathVariable Long id,
            @AuthenticationPrincipal UserAccount currentUser
    ) {
        return channelService.toggleSubscribe(id, currentUser);
    }

    @GetMapping("/subscriptions")
    public List<SubscribedChannelDto> getSubscriptions(@AuthenticationPrincipal UserAccount currentUser) {
        return channelService.getSubscribedChannels(currentUser);
    }

    @GetMapping("/subscriptions/feed")
    public List<VideoSummaryDto> getSubscriptionFeed(@AuthenticationPrincipal UserAccount currentUser) {
        return channelService.getSubscriptionFeed(currentUser);
    }

    @GetMapping("/history")
    public List<VideoSummaryDto> getWatchHistory(@AuthenticationPrincipal UserAccount currentUser) {
        return videoService.getWatchHistory(currentUser);
    }

    @GetMapping("/liked")
    public List<VideoSummaryDto> getLikedVideos(@AuthenticationPrincipal UserAccount currentUser) {
        return videoService.getLikedVideos(currentUser);
    }
}
