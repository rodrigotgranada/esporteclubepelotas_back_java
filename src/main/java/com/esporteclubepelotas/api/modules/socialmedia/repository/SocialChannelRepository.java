package com.esporteclubepelotas.api.modules.socialmedia.repository;

import com.esporteclubepelotas.api.modules.socialmedia.entity.SocialChannel;
import com.esporteclubepelotas.api.modules.socialmedia.model.SocialPlatform;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SocialChannelRepository extends JpaRepository<SocialChannel, String> {

    List<SocialChannel> findAllByOrderByPlatformAsc();

    Optional<SocialChannel> findByPlatform(SocialPlatform platform);
}
