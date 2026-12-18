package com.ytclone.repository;

import com.ytclone.entity.WatchHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface WatchHistoryRepository extends JpaRepository<WatchHistory, Long> {
    Optional<WatchHistory> findByUserIdAndVideoId(Long userId, Long videoId);

    @Modifying
    @Query("DELETE FROM WatchHistory h WHERE h.video.id = :videoId")
    void deleteByVideoId(@Param("videoId") Long videoId);

    @Query("SELECT h FROM WatchHistory h JOIN FETCH h.video v JOIN FETCH v.channel WHERE h.user.id = :userId ORDER BY h.watchedAt DESC")
    List<WatchHistory> findByUserIdWithVideoOrderByWatchedAtDesc(@Param("userId") Long userId);
}
