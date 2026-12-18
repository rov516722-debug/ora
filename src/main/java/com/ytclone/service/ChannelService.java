package com.ytclone.service;

import com.ytclone.dto.ApiDtos.ChannelDto;
import com.ytclone.dto.ApiDtos.SubscribeResponse;
import com.ytclone.dto.ApiDtos.SubscribedChannelDto;
import com.ytclone.dto.ApiDtos.UpdateChannelRequest;
import com.ytclone.dto.ApiDtos.VideoSummaryDto;
import com.ytclone.entity.Subscription;
import com.ytclone.entity.UserAccount;
import com.ytclone.repository.SubscriptionRepository;
import com.ytclone.repository.UserAccountRepository;
import com.ytclone.repository.VideoRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

@Service
public class ChannelService {

    private final UserAccountRepository userRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final VideoRepository videoRepository;
    private final VideoService videoService;

    public ChannelService(
            UserAccountRepository userRepository,
            SubscriptionRepository subscriptionRepository,
            VideoRepository videoRepository,
            VideoService videoService
    ) {
        this.userRepository = userRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.videoRepository = videoRepository;
        this.videoService = videoService;
    }

    @Transactional(readOnly = true)
    public ChannelDto getChannel(Long channelId, UserAccount currentUser) {
        UserAccount channel = userRepository.findById(channelId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Channel not found"));

        long subs = subscriptionRepository.countByChannelId(channelId);
        boolean subscribed = currentUser != null
                && subscriptionRepository.existsBySubscriberIdAndChannelId(currentUser.getId(), channelId);
        boolean owner = currentUser != null && currentUser.getId().equals(channelId);
        List<VideoSummaryDto> videos = videoRepository.findByChannelIdWithChannel(channelId)
                .stream()
                .map(videoService::toSummary)
                .toList();

        return new ChannelDto(
                channel.getId(),
                channel.getUsername(),
                channel.getDisplayName(),
                channel.getAvatarColor(),
                channel.getDescription(),
                subs,
                subscribed,
                owner,
                channel.getCreatedAt(),
                videos
        );
    }

    @Transactional
    public ChannelDto updateMyChannel(UserAccount currentUser, UpdateChannelRequest req) {
        UserAccount user = userRepository.findById(currentUser.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        user.setDisplayName(req.displayName().trim());
        user.setDescription(req.description() != null ? req.description().trim() : "");
        userRepository.save(user);
        return getChannel(user.getId(), user);
    }

    @Transactional
    public SubscribeResponse toggleSubscribe(Long channelId, UserAccount currentUser) {
        if (currentUser.getId().equals(channelId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You cannot subscribe to your own channel");
        }
        UserAccount channel = userRepository.findById(channelId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Channel not found"));

        Optional<Subscription> existing = subscriptionRepository
                .findBySubscriberIdAndChannelId(currentUser.getId(), channelId);

        boolean subscribed;
        if (existing.isPresent()) {
            subscriptionRepository.delete(existing.get());
            subscribed = false;
        } else {
            Subscription sub = new Subscription();
            sub.setSubscriber(currentUser);
            sub.setChannel(channel);
            subscriptionRepository.save(sub);
            subscribed = true;
        }
        long count = subscriptionRepository.countByChannelId(channelId);
        return new SubscribeResponse(subscribed, count);
    }

    @Transactional(readOnly = true)
    public List<SubscribedChannelDto> getSubscribedChannels(UserAccount currentUser) {
        return subscriptionRepository.findBySubscriberIdWithChannel(currentUser.getId()).stream()
                .map(s -> new SubscribedChannelDto(
                        s.getChannel().getId(),
                        s.getChannel().getUsername(),
                        s.getChannel().getDisplayName(),
                        s.getChannel().getAvatarColor()
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<VideoSummaryDto> getSubscriptionFeed(UserAccount currentUser) {
        List<Long> channelIds = subscriptionRepository.findBySubscriberIdWithChannel(currentUser.getId())
                .stream()
                .map(s -> s.getChannel().getId())
                .toList();
        if (channelIds.isEmpty()) {
            return List.of();
        }
        return videoRepository.findByChannelIdInWithChannel(channelIds).stream()
                .map(videoService::toSummary)
                .toList();
    }
}
