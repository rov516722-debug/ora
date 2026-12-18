package com.ytclone.repository;

import com.ytclone.entity.Video;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface VideoRepository extends JpaRepository<Video, Long> {

    @Query("SELECT v FROM Video v JOIN FETCH v.channel ORDER BY v.createdAt DESC")
    List<Video> findAllWithChannelOrderByCreatedAtDesc();

    @Query("SELECT v FROM Video v JOIN FETCH v.channel ORDER BY v.viewsCount DESC, v.createdAt DESC")
    List<Video> findAllWithChannelOrderByViewsDesc();

    @Query("SELECT v FROM Video v JOIN FETCH v.channel WHERE LOWER(v.category) = LOWER(:category) ORDER BY v.createdAt DESC")
    List<Video> findByCategoryWithChannel(@Param("category") String category);

    @Query("""
        SELECT v FROM Video v JOIN FETCH v.channel
        WHERE LOWER(v.title) LIKE LOWER(CONCAT('%', :q, '%'))
           OR LOWER(v.category) LIKE LOWER(CONCAT('%', :q, '%'))
           OR LOWER(v.channel.displayName) LIKE LOWER(CONCAT('%', :q, '%'))
        ORDER BY v.createdAt DESC
        """)
    List<Video> searchWithChannel(@Param("q") String q);

    @Query("SELECT v FROM Video v JOIN FETCH v.channel WHERE v.id = :id")
    Optional<Video> findByIdWithChannel(@Param("id") Long id);

    @Query("SELECT v FROM Video v JOIN FETCH v.channel WHERE v.channel.id = :channelId ORDER BY v.createdAt DESC")
    List<Video> findByChannelIdWithChannel(@Param("channelId") Long channelId);

    @Query("SELECT v FROM Video v JOIN FETCH v.channel WHERE v.channel.id IN :channelIds ORDER BY v.createdAt DESC")
    List<Video> findByChannelIdInWithChannel(@Param("channelIds") List<Long> channelIds);

    @Modifying
    @Query("UPDATE Video v SET v.viewsCount = v.viewsCount + 1 WHERE v.id = :id")
    void incrementViews(@Param("id") Long id);
}
