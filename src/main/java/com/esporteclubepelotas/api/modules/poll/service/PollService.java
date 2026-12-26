package com.esporteclubepelotas.api.modules.poll.service;

import com.esporteclubepelotas.api.common.exception.BusinessException;
import com.esporteclubepelotas.api.common.exception.ResourceNotFoundException;
import com.esporteclubepelotas.api.common.security.UserPrincipal;
import com.esporteclubepelotas.api.common.websocket.PortalWebSocketHandler;
import com.esporteclubepelotas.api.modules.poll.dto.*;
import com.esporteclubepelotas.api.modules.poll.entity.Poll;
import com.esporteclubepelotas.api.modules.poll.entity.PollOption;
import com.esporteclubepelotas.api.modules.poll.entity.PollVote;
import com.esporteclubepelotas.api.modules.poll.repository.PollOptionRepository;
import com.esporteclubepelotas.api.modules.poll.repository.PollRepository;
import com.esporteclubepelotas.api.modules.poll.repository.PollVoteRepository;
import com.esporteclubepelotas.api.modules.setting.entity.Setting;
import com.esporteclubepelotas.api.modules.setting.repository.SettingRepository;
import com.esporteclubepelotas.api.modules.user.entity.User;
import com.esporteclubepelotas.api.modules.user.entity.UserStatus;
import com.esporteclubepelotas.api.modules.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class PollService {

    private static final int MIN_IDENTIFIED_NAME_LENGTH = 3;

    private final PollRepository pollRepository;
    private final PollOptionRepository pollOptionRepository;
    private final PollVoteRepository pollVoteRepository;
    private final UserRepository userRepository;
    private final SettingRepository settingRepository;
    private final PortalWebSocketHandler webSocketHandler;
    private final PollVoterIdentityHelper voterIdentityHelper;

    @Transactional(readOnly = true)
    public Optional<PollDto> getActivePoll(UserPrincipal principal, List<String> voterTokenHashes) {
        return pollRepository.findFirstActive()
                .map(poll -> toDto(poll, principal, voterTokenHashes));
    }

    @Transactional(readOnly = true)
    public PollDto getPollById(UUID id, UserPrincipal principal, List<String> voterTokenHashes) {
        Poll poll = pollRepository.findByIdWithOptions(id)
                .orElseThrow(() -> new ResourceNotFoundException("Enquete não encontrada: " + id));
        return toDto(poll, principal, voterTokenHashes);
    }

    @Transactional
    public PollDto vote(
            UUID pollId,
            VotePollDto dto,
            UserPrincipal principal,
            String primaryVoterTokenHash,
            List<String> candidateVoterTokenHashes,
            String voterIpHash
    ) {
        Poll poll = pollRepository.findByIdWithOptions(pollId)
                .orElseThrow(() -> new ResourceNotFoundException("Enquete não encontrada: " + pollId));

        validatePollOpenForVoting(poll);

        PollOption option = pollOptionRepository.findById(dto.getOptionId())
                .orElseThrow(() -> new ResourceNotFoundException("Opção de voto não encontrada: " + dto.getOptionId()));

        if (!option.getPoll().getId().equals(pollId)) {
            throw new BusinessException("Opção não pertence a esta enquete.");
        }

        String normalizedVoterName = voterIdentityHelper.normalizeVoterName(dto.getVoterName());

        if (principal != null && principal.getId() != null && !principal.getId().isBlank()) {
            registerAuthenticatedVote(poll, option, principal, normalizedVoterName);
        } else {
            registerPublicVisitorVote(
                    poll,
                    option,
                    normalizedVoterName,
                    primaryVoterTokenHash,
                    candidateVoterTokenHashes,
                    voterIpHash
            );
        }

        // clearAutomatically=true garante leitura fresca da contagem atualizada logo abaixo
        pollOptionRepository.incrementVoteCount(option.getId());

        webSocketHandler.broadcastAfterCommit("polls", "VOTE_CAST", pollId.toString());

        List<String> effectiveHashes = (primaryVoterTokenHash != null && !primaryVoterTokenHash.isBlank())
                ? List.of(primaryVoterTokenHash)
                : candidateVoterTokenHashes;
        return getPollById(pollId, principal, effectiveHashes);
    }

    private void validatePollOpenForVoting(Poll poll) {
        if (!poll.isActive()) {
            throw new BusinessException("Esta enquete já foi encerrada.");
        }

        Instant now = Instant.now();
        if (poll.getStartsAt() != null && now.isBefore(poll.getStartsAt())) {
            throw new BusinessException("Esta enquete ainda não foi iniciada.");
        }
        if (poll.getEndsAt() != null && now.isAfter(poll.getEndsAt())) {
            throw new BusinessException("O prazo de votação desta enquete já encerrou.");
        }
    }

    private void registerAuthenticatedVote(
            Poll poll,
            PollOption option,
            UserPrincipal principal,
            String customVoterName
    ) {
        User voter = userRepository.findById(principal.getId())
                .orElseThrow(() -> new BusinessException("Usuário não encontrado."));

        if (!voter.isActive() || voter.getStatus() != UserStatus.ACTIVE) {
            throw new BusinessException("Sua conta precisa estar ativa para votar.");
        }

        // Regra de ouro: verifica status atual no banco de dados (não confia apenas no JWT em cache)
        if (poll.isOnlyMembers()) {
            List<String> roleNames = voter.getEffectiveRoleNames();
            boolean isActiveSocio = voter.isSocio() && "ACTIVE".equalsIgnoreCase(voter.getSocioStatus());
            boolean isAdminOrOwner = roleNames.contains("ADMIN") || roleNames.contains("OWNER");
            if (!isActiveSocio && !isAdminOrOwner) {
                throw new BusinessException("A votação nesta enquete é exclusiva para sócios adimplentes do Esporte Clube Pelotas.");
            }
        }

        String userId = voter.getId();
        if (pollVoteRepository.existsByPollIdAndUserId(poll.getId(), userId)) {
            throw new BusinessException("Você já registrou o seu voto nesta enquete.");
        }

        String displayVoterName = customVoterName != null ? customVoterName : formatUserDisplayName(voter);
        PollVote vote = PollVote.builder()
                .pollId(poll.getId())
                .optionId(option.getId())
                .userId(userId)
                .userRole(voter.getRole() != null ? voter.getRole().getName() : "USER")
                .voterName(displayVoterName)
                .build();
        pollVoteRepository.save(vote);
    }

    private void registerPublicVisitorVote(
            Poll poll,
            PollOption option,
            String normalizedVoterName,
            String primaryVoterTokenHash,
            List<String> candidateVoterTokenHashes,
            String voterIpHash
    ) {
        if (isPublicAuthEnabled()) {
            throw new BusinessException("É necessário estar autenticado para votar.", HttpStatus.UNAUTHORIZED);
        }

        if (poll.isOnlyMembers()) {
            throw new BusinessException(
                    "Esta enquete é exclusiva para sócios e membros autenticados.",
                    HttpStatus.FORBIDDEN
            );
        }

        if (poll.isRequireIdentification()
                && (normalizedVoterName == null || normalizedVoterName.length() < MIN_IDENTIFIED_NAME_LENGTH)) {
            throw new BusinessException("Informe seu nome completo (mínimo 3 caracteres) para votar nesta enquete.");
        }

        List<String> hashesToCheck = (candidateVoterTokenHashes != null && !candidateVoterTokenHashes.isEmpty())
                ? candidateVoterTokenHashes
                : (primaryVoterTokenHash != null ? List.of(primaryVoterTokenHash) : List.of());

        if (!hashesToCheck.isEmpty()
                && pollVoteRepository.findFirstByPollIdAndVoterTokenHashIn(poll.getId(), hashesToCheck).isPresent()) {
            throw new BusinessException("Este navegador já registrou um voto nesta enquete.");
        }

        if (voterIpHash != null && !voterIpHash.isBlank()) {
            long ipVotesCount = pollVoteRepository.countByPollIdAndVoterIpHashAndUserIdIsNull(poll.getId(), voterIpHash);
            if (ipVotesCount >= PollVoterIdentityHelper.MAX_VOTES_PER_IP_PER_POLL) {
                throw new BusinessException(
                        "Limite de " + PollVoterIdentityHelper.MAX_VOTES_PER_IP_PER_POLL
                                + " votos por conexão atingido nesta enquete."
                );
            }
        }

        PollVote vote = PollVote.builder()
                .pollId(poll.getId())
                .optionId(option.getId())
                .userId(null)
                .userRole("PUBLIC")
                .voterName(normalizedVoterName)
                .voterTokenHash(primaryVoterTokenHash)
                .voterIpHash(voterIpHash)
                .build();
        pollVoteRepository.save(vote);
    }

    private String formatUserDisplayName(User user) {
        if (user == null) return null;
        String first = user.getFirstName() != null ? user.getFirstName().trim() : "";
        String last = user.getLastName() != null ? user.getLastName().trim() : "";
        String joined = (first + " " + last).trim();
        return voterIdentityHelper.normalizeVoterName(joined);
    }

    private boolean isPublicAuthEnabled() {
        Setting settings = settingRepository.findFirstByOrderByIdAsc().orElse(null);
        return settings == null || settings.getPublicAuthEnabled() == null || settings.getPublicAuthEnabled();
    }

    @Transactional(readOnly = true)
    public List<PollDto> listAllAdmin() {
        return pollRepository.findAllByOrderByCreatedAtDesc()
                .stream().map(p -> toDto(p, null, List.of())).toList();
    }

    @Transactional(readOnly = true)
    public List<PollVoteRecordDto> listVotesAdmin(UUID pollId) {
        Poll poll = pollRepository.findByIdWithOptions(pollId)
                .orElseThrow(() -> new ResourceNotFoundException("Enquete não encontrada: " + pollId));

        Map<UUID, String> optionTitles = new HashMap<>();
        if (poll.getOptions() != null) {
            for (PollOption opt : poll.getOptions()) {
                optionTitles.put(opt.getId(), opt.getTitle());
            }
        }

        List<PollVote> votes = pollVoteRepository.findByPollIdOrderByCreatedAtDesc(pollId);
        List<String> userIds = votes.stream()
                .map(PollVote::getUserId)
                .filter(id -> id != null && !id.isBlank())
                .distinct()
                .toList();

        Map<String, String> userNames = new HashMap<>();
        if (!userIds.isEmpty()) {
            userRepository.findAllById(userIds).forEach(u -> {
                String fullName = formatUserDisplayName(u);
                if (fullName != null) {
                    userNames.put(u.getId(), fullName);
                }
            });
        }

        return votes.stream().map(vote -> {
            String explicitName = vote.getVoterName() != null && !vote.getVoterName().isBlank()
                    ? vote.getVoterName().trim()
                    : null;
            String userName = vote.getUserId() != null ? userNames.get(vote.getUserId()) : null;
            String resolvedName = explicitName != null ? explicitName : userName;
            boolean isAnonymous = resolvedName == null || resolvedName.isBlank();

            return PollVoteRecordDto.builder()
                    .id(vote.getId())
                    .optionId(vote.getOptionId())
                    .optionTitle(optionTitles.getOrDefault(vote.getOptionId(), "Opção removida"))
                    .voterDisplayName(isAnonymous ? "Torcedor Anônimo" : resolvedName)
                    .voterOrigin(vote.getUserRole())
                    .anonymous(isAnonymous)
                    .createdAt(vote.getCreatedAt())
                    .build();
        }).toList();
    }

    @Transactional
    public PollDto create(CreatePollDto dto) {
        boolean onlyMembers = dto.isOnlyMembers();
        boolean requireIdentification = !onlyMembers && dto.isRequireIdentification();

        Poll poll = Poll.builder()
                .title(dto.getTitle().trim())
                .description(dto.getDescription())
                .onlyMembers(onlyMembers)
                .requireIdentification(requireIdentification)
                .active(dto.isActive())
                .startsAt(dto.getStartsAt())
                .endsAt(dto.getEndsAt())
                .options(new ArrayList<>())
                .build();

        int order = 1;
        for (String optTitle : dto.getOptions()) {
            if (optTitle != null && !optTitle.isBlank()) {
                PollOption opt = PollOption.builder()
                        .poll(poll)
                        .title(optTitle.trim())
                        .votesCount(0)
                        .displayOrder(order++)
                        .build();
                poll.getOptions().add(opt);
            }
        }

        poll = pollRepository.save(poll);
        webSocketHandler.broadcastAfterCommit("polls", "POLL_CREATED", poll.getId().toString());
        return toDto(poll, null, List.of());
    }

    @Transactional
    public PollDto update(UUID id, UpdatePollDto dto) {
        Poll poll = pollRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Enquete não encontrada: " + id));

        if (dto.getTitle() != null && !dto.getTitle().isBlank()) {
            poll.setTitle(dto.getTitle().trim());
        }
        if (dto.getDescription() != null) {
            poll.setDescription(dto.getDescription());
        }
        if (dto.getOnlyMembers() != null) {
            poll.setOnlyMembers(dto.getOnlyMembers());
            if (Boolean.TRUE.equals(dto.getOnlyMembers())) {
                poll.setRequireIdentification(false);
            }
        }
        if (dto.getRequireIdentification() != null && !poll.isOnlyMembers()) {
            poll.setRequireIdentification(dto.getRequireIdentification());
        }
        if (dto.getActive() != null) {
            poll.setActive(dto.getActive());
        }
        if (dto.getStartsAt() != null) {
            poll.setStartsAt(dto.getStartsAt());
        }
        if (dto.getEndsAt() != null) {
            poll.setEndsAt(dto.getEndsAt());
        }
        if (dto.getOptions() != null && !dto.getOptions().isEmpty()) {
            syncPollOptions(poll, dto.getOptions());
        }

        poll = pollRepository.save(poll);
        webSocketHandler.broadcastAfterCommit("polls", "POLL_UPDATED", poll.getId().toString());
        return toDto(poll, null, List.of());
    }

    private void syncPollOptions(Poll poll, List<String> requestedTitles) {
        List<String> cleanTitles = requestedTitles.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .distinct()
                .toList();
        if (cleanTitles.size() < 2) {
            return;
        }
        Map<String, PollOption> existingByTitle = new LinkedHashMap<>();
        for (PollOption opt : poll.getOptions()) {
            existingByTitle.put(opt.getTitle().trim().toLowerCase(), opt);
        }
        // Remove apenas opções zeradas em votos que saíram da lista (preserva histórico FK com votos)
        poll.getOptions().removeIf(opt -> opt.getVotesCount() == 0 && cleanTitles.stream().noneMatch(t -> t.equalsIgnoreCase(opt.getTitle())));
        int order = 1;
        for (String title : cleanTitles) {
            PollOption match = existingByTitle.get(title.toLowerCase());
            if (match != null) {
                match.setTitle(title);
                match.setDisplayOrder(order++);
            } else {
                poll.getOptions().add(PollOption.builder()
                        .poll(poll)
                        .title(title)
                        .votesCount(0)
                        .displayOrder(order++)
                        .build());
            }
        }
    }

    @Transactional
    public PollDto toggleActive(UUID id) {
        Poll poll = pollRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Enquete não encontrada: " + id));

        poll.setActive(!poll.isActive());
        poll = pollRepository.save(poll);
        webSocketHandler.broadcastAfterCommit("polls", "POLL_TOGGLED", poll.getId().toString());
        return toDto(poll, null, List.of());
    }

    @Transactional
    public void delete(UUID id) {
        Poll poll = pollRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Enquete não encontrada: " + id));
        pollRepository.delete(poll);
        webSocketHandler.broadcastAfterCommit("polls", "POLL_DELETED", id.toString());
    }

    private PollDto toDto(Poll poll, UserPrincipal principal, List<String> voterTokenHashes) {
        int totalVotes = 0;
        if (poll.getOptions() != null) {
            for (PollOption opt : poll.getOptions()) {
                totalVotes += (opt.getVotesCount() != null ? opt.getVotesCount() : 0);
            }
        }

        final int finalTotal = totalVotes;
        List<PollOptionDto> optionDtos = new ArrayList<>();
        if (poll.getOptions() != null) {
            for (PollOption opt : poll.getOptions()) {
                int votes = opt.getVotesCount() != null ? opt.getVotesCount() : 0;
                double pct = finalTotal > 0 ? ((double) votes / finalTotal) * 100.0 : 0.0;
                pct = Math.round(pct * 10.0) / 10.0;

                optionDtos.add(PollOptionDto.builder()
                        .id(opt.getId())
                        .title(opt.getTitle())
                        .votesCount(votes)
                        .displayOrder(opt.getDisplayOrder())
                        .percentage(pct)
                        .build());
            }
        }

        boolean hasVoted = false;
        UUID votedOptionId = null;
        if (principal != null && principal.getId() != null && !principal.getId().isBlank()) {
            Optional<PollVote> voteOpt = pollVoteRepository.findByPollIdAndUserId(poll.getId(), principal.getId());
            if (voteOpt.isPresent()) {
                hasVoted = true;
                votedOptionId = voteOpt.get().getOptionId();
            }
        } else if (voterTokenHashes != null && !voterTokenHashes.isEmpty()) {
            Optional<PollVote> voteOpt = pollVoteRepository.findFirstByPollIdAndVoterTokenHashIn(poll.getId(), voterTokenHashes);
            if (voteOpt.isPresent()) {
                hasVoted = true;
                votedOptionId = voteOpt.get().getOptionId();
            }
        }

        return PollDto.builder()
                .id(poll.getId())
                .title(poll.getTitle())
                .description(poll.getDescription())
                .onlyMembers(poll.isOnlyMembers())
                .requireIdentification(poll.isRequireIdentification())
                .active(poll.isActive())
                .startsAt(poll.getStartsAt())
                .endsAt(poll.getEndsAt())
                .totalVotes(totalVotes)
                .userHasVoted(hasVoted)
                .userVotedOptionId(votedOptionId)
                .options(optionDtos)
                .createdAt(poll.getCreatedAt())
                .updatedAt(poll.getUpdatedAt())
                .build();
    }
}
