package com.esporteclubepelotas.api.modules.poll.repository;

import com.esporteclubepelotas.api.modules.poll.entity.PollVote;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PollVoteRepository extends JpaRepository<PollVote, UUID> {

    boolean existsByPollIdAndUserId(UUID pollId, String userId);

    Optional<PollVote> findByPollIdAndUserId(UUID pollId, String userId);

    boolean existsByPollIdAndVoterTokenHash(UUID pollId, String voterTokenHash);

    Optional<PollVote> findFirstByPollIdAndVoterTokenHashIn(UUID pollId, List<String> voterTokenHashes);

    long countByPollIdAndVoterIpHashAndUserIdIsNull(UUID pollId, String voterIpHash);

    List<PollVote> findByPollIdOrderByCreatedAtDesc(UUID pollId);

    long countByPollId(UUID pollId);
}
