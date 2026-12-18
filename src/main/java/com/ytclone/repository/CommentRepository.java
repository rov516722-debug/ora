package com.ytclone.repository;

import com.ytclone.entity.Comment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface CommentRepository extends JpaRepository<Comment, Long> {

    @Query("SELECT c FROM Comment c JOIN FETCH c.user WHERE c.video.id = :videoId ORDER BY c.createdAt DESC")
    List<Comment> findByVideoIdWithUserOrderByCreatedAtDesc(@Param("videoId") Long videoId);

    long countByVideoId(Long videoId);

    @Modifying
    @Query("DELETE FROM Comment c WHERE c.video.id = :videoId")
    void deleteByVideoId(@Param("videoId") Long videoId);
}
