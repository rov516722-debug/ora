package com.ytclone.repository;

import com.ytclone.entity.VideoReaction;
import com.ytclone.entity.VideoReaction.ReactionType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface VideoReactionRepository extends JpaRepository<VideoReaction, Long> {
    Optional<VideoReaction> findByVideoIdAndUserId(Long videoId, Long userId);
    long countByVideoIdAndReactionType(Long videoId, ReactionType reactionType);

    @Modifying
    @Query("DELETE FROM VideoReaction r WHERE r.video.id = :videoId")
    void deleteByVideoId(@Param("videoId") Long videoId);

    @Query("SELECT r FROM VideoReaction r JOIN FETCH r.video v JOIN FETCH v.channel WHERE r.user.id = :userId AND r.reactionType = :type ORDER BY r.createdAt DESC")
    List<VideoReaction> findByUserIdAndReactionTypeWithVideo(@Param("userId") Long userId, @Param("type") ReactionType type);
}
