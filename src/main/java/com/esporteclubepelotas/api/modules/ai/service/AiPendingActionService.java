package com.esporteclubepelotas.api.modules.ai.service;

import com.esporteclubepelotas.api.common.dto.PageResponseDto;
import com.esporteclubepelotas.api.common.exception.BusinessException;
import com.esporteclubepelotas.api.common.exception.ResourceNotFoundException;
import com.esporteclubepelotas.api.modules.ai.dto.AiPendingActionDto;
import com.esporteclubepelotas.api.modules.ai.entity.AiPendingAction;
import com.esporteclubepelotas.api.modules.ai.entity.AiPendingActionStatus;
import com.esporteclubepelotas.api.modules.ai.repository.AiPendingActionRepository;
import com.esporteclubepelotas.api.modules.match.entity.Match;
import com.esporteclubepelotas.api.modules.match.entity.MatchEvent;
import com.esporteclubepelotas.api.modules.match.repository.MatchEventRepository;
import com.esporteclubepelotas.api.modules.match.repository.MatchRepository;
import com.esporteclubepelotas.api.modules.news.dto.CreateNewsDto;
import com.esporteclubepelotas.api.modules.news.dto.NewsArticleDto;
import com.esporteclubepelotas.api.modules.news.entity.NewsStatus;
import com.esporteclubepelotas.api.modules.news.repository.NewsCategoryRepository;
import com.esporteclubepelotas.api.modules.news.service.NewsAdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
public class AiPendingActionService {

    public static final String ACTION_POST_MATCH_DRAFT = "POST_MATCH_NEWS_DRAFT";

    private final AiPendingActionRepository pendingActionRepository;
    private final MatchRepository matchRepository;
    private final MatchEventRepository matchEventRepository;
    private final NewsCategoryRepository newsCategoryRepository;
    private final NewsAdminService newsAdminService;

    @Transactional
    public AiPendingAction createPostMatchDraftProposal(
            UUID matchId,
            String categoryId,
            String tone,
            String traceId,
            String requestedByUserId
    ) {
        Match match = matchRepository.findActiveById(matchId)
                .orElseThrow(() -> new ResourceNotFoundException("Partida não encontrada para gerar rascunho: " + matchId));

        List<MatchEvent> events = matchEventRepository.findByMatchIdOrderByTimelineAsc(match.getId());
        int pelScore = match.getPelotasScore() != null ? match.getPelotasScore() : 0;
        int oppScore = match.getOpponentScore() != null ? match.getOpponentScore() : 0;

        String title = String.format("Pelotas %d x %d %s — %s",
                pelScore, oppScore, match.getOpponentName(), match.getRoundName());
        String subtitle = String.format("Confira os detalhes da partida válida por %s no estádio %s (tom: %s).",
                match.getChampionship().getName(), match.getStadiumName(), tone);
        String summary = String.format("Placar oficial: Pelotas %d x %d %s, com %d lance(s) registrado(s) no minuto a minuto.",
                pelScore, oppScore, match.getOpponentName(), events.size());

        Map<String, Object> tiptapDoc = buildTiptapDocument(match, events, pelScore, oppScore);

        AiPendingAction action = AiPendingAction.builder()
                .traceId(traceId)
                .actionType(ACTION_POST_MATCH_DRAFT)
                .targetMatchId(match.getId())
                .status(AiPendingActionStatus.AGUARDANDO_APROVACAO)
                .proposedTitle(truncate(title, 200))
                .proposedSubtitle(truncate(subtitle, 300))
                .proposedSummary(truncate(summary, 500))
                .proposedContent(tiptapDoc)
                .categoryId(categoryId)
                .requestedByUserId(requestedByUserId)
                .build();

        return pendingActionRepository.save(action);
    }

    @Transactional(readOnly = true)
    public PageResponseDto<AiPendingActionDto> listActions(AiPendingActionStatus status, int page, int limit) {
        int safePage = Math.max(1, page);
        int safeLimit = Math.min(100, Math.max(1, limit));
        PageRequest pageable = PageRequest.of(safePage - 1, safeLimit);

        Page<AiPendingAction> result = status != null
                ? pendingActionRepository.findByStatusOrderByCreatedAtDesc(status, pageable)
                : pendingActionRepository.findAllByOrderByCreatedAtDesc(pageable);

        return PageResponseDto.<AiPendingActionDto>builder()
                .data(result.getContent().stream().map(AiPendingActionDto::fromEntity).toList())
                .total(result.getTotalElements())
                .page(safePage)
                .limit(safeLimit)
                .build();
    }

    @Transactional
    public AiPendingActionDto approveAction(UUID actionId, String reviewerUserId, String overrideCategoryId, String notes) {
        AiPendingAction action = pendingActionRepository.findById(actionId)
                .orElseThrow(() -> new ResourceNotFoundException("Ação pendente não encontrada: " + actionId));

        if (action.getStatus() != AiPendingActionStatus.AGUARDANDO_APROVACAO) {
            throw new BusinessException("Esta ação já foi revisada anteriormente (status: " + action.getStatus() + ").");
        }

        String resolvedCategoryId = resolveCategoryId(overrideCategoryId, action.getCategoryId());
        CreateNewsDto draftDto = CreateNewsDto.builder()
                .title(action.getProposedTitle())
                .subtitle(action.getProposedSubtitle())
                .summary(action.getProposedSummary())
                .content(action.getProposedContent())
                .category(resolvedCategoryId)
                .status(NewsStatus.DRAFT)
                .showOnHomepage(false)
                .sendNewsletter(false)
                .build();

        NewsArticleDto createdArticle = newsAdminService.create(draftDto, reviewerUserId);

        action.setStatus(AiPendingActionStatus.APROVADO);
        action.setReviewedByUserId(reviewerUserId);
        action.setReviewedAt(Instant.now());
        action.setReviewNotes(truncate(notes, 300));
        action.setCreatedNewsArticleId(UUID.fromString(createdArticle.getId()));

        return AiPendingActionDto.fromEntity(pendingActionRepository.save(action));
    }

    @Transactional
    public AiPendingActionDto rejectAction(UUID actionId, String reviewerUserId, String reason) {
        AiPendingAction action = pendingActionRepository.findById(actionId)
                .orElseThrow(() -> new ResourceNotFoundException("Ação pendente não encontrada: " + actionId));

        if (action.getStatus() != AiPendingActionStatus.AGUARDANDO_APROVACAO) {
            throw new BusinessException("Esta ação já foi revisada anteriormente (status: " + action.getStatus() + ").");
        }

        action.setStatus(AiPendingActionStatus.REJEITADO);
        action.setReviewedByUserId(reviewerUserId);
        action.setReviewedAt(Instant.now());
        action.setReviewNotes(truncate(reason, 300));

        return AiPendingActionDto.fromEntity(pendingActionRepository.save(action));
    }

    private String resolveCategoryId(String overrideId, String storedId) {
        if (overrideId != null && !overrideId.isBlank()) {
            return overrideId.trim();
        }
        if (storedId != null && !storedId.isBlank()) {
            return storedId.trim();
        }
        return newsCategoryRepository.findByIsActiveTrueOrderByDisplayOrderAscNameAsc().stream()
                .findFirst()
                .map(c -> c.getId().toString())
                .orElseThrow(() -> new BusinessException("Nenhuma categoria ativa de notícias encontrada para salvar rascunho."));
    }

    private Map<String, Object> buildTiptapDocument(Match match, List<MatchEvent> events, int pelScore, int oppScore) {
        List<Map<String, Object>> paragraphs = new ArrayList<>();
        paragraphs.add(paragraph(String.format(
                "Em duelo válido pela %s (%s), o Esporte Clube Pelotas enfrentou %s no estádio %s com placar de Pelotas %d x %d %s.",
                match.getChampionship().getName(),
                match.getRoundName(),
                match.getOpponentName(),
                match.getStadiumName(),
                pelScore,
                oppScore,
                match.getOpponentName()
        )));

        if (events.isEmpty()) {
            paragraphs.add(paragraph("A partida encerrou sem eventos detalhados no minuto a minuto."));
        } else {
            StringBuilder timelineText = new StringBuilder("Principais lances registrados na súmula: ");
            for (int i = 0; i < events.size(); i++) {
                MatchEvent ev = events.get(i);
                if (i > 0) timelineText.append(" | ");
                timelineText.append(ev.getMinute()).append("' - ").append(ev.getTitle());
            }
            paragraphs.add(paragraph(timelineText.toString()));
        }

        return Map.of("type", "doc", "content", paragraphs);
    }

    private Map<String, Object> paragraph(String text) {
        return Map.of(
                "type", "paragraph",
                "content", List.of(Map.of("type", "text", "text", text))
        );
    }

    private String truncate(String val, int maxLen) {
        if (val == null || val.length() <= maxLen) return val;
        return val.substring(0, maxLen);
    }
}
