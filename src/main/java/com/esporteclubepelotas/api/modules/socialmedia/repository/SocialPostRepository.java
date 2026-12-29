package com.esporteclubepelotas.api.modules.socialmedia.repository;

import com.esporteclubepelotas.api.modules.socialmedia.entity.SocialPost;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface SocialPostRepository extends JpaRepository<SocialPost, UUID> {

    @Query("SELECT DISTINCT p FROM SocialPost p LEFT JOIN FETCH p.targets ORDER BY p.createdAt DESC")
    List<SocialPost> findAllWithTargetsOrderByCreatedAtDesc();
}
