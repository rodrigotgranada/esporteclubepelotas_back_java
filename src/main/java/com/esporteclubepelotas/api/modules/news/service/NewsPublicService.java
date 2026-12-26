package com.esporteclubepelotas.api.modules.news.service;

import com.esporteclubepelotas.api.common.exception.BusinessException;
import com.esporteclubepelotas.api.common.exception.ResourceNotFoundException;
import com.esporteclubepelotas.api.modules.news.dto.*;
import com.esporteclubepelotas.api.modules.news.entity.*;
import com.esporteclubepelotas.api.modules.news.helper.NewsMapperHelper;
import com.esporteclubepelotas.api.modules.news.repository.*;
import com.esporteclubepelotas.api.modules.systemmodule.service.SystemModuleService;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class NewsPublicService {

    private final NewsArticleRepository articleRepository;
    private final NewsCategoryRepository categoryRepository;
    private final SystemModuleService moduleService;

    private boolean isArticleModuleActive(NewsArticle article) {
        if (article.isFemale() && !moduleService.isModuleActive("female")) {
            return false;
        }
        if (article.isYouth() && !moduleService.isModuleActive("youth")) {
            return false;
        }
        if (!article.isFemale() && !article.isYouth() && !moduleService.isModuleActive("news")) {
            return false;
        }
        return true;
    }

    private boolean isPubliclyVisible(NewsArticle article, Instant now) {
        if (article == null || !article.isActive()) {
            return false;
        }
        return (article.getStatus() == NewsStatus.PUBLISHED || article.getStatus() == NewsStatus.SCHEDULED)
                && article.getPublishedAt() != null
                && !article.getPublishedAt().isAfter(now);
    }

    private NewsArticle findActiveArticleBySlugOrId(String slugOrId) {
        String clean = slugOrId.trim().toLowerCase();
        NewsArticle article = null;
        try {
            UUID id = UUID.fromString(slugOrId.trim());
            article = articleRepository.findById(id).filter(NewsArticle::isActive).orElse(null);
        } catch (IllegalArgumentException ignored) {}

        if (article == null) {
            article = articleRepository.findBySlugAndIsActiveTrue(clean)
                    .orElseGet(() -> articleRepository.findByPreviousSlugNative("[\"" + clean + "\"]")
                            .orElse(null));
        }

        if (!isPubliclyVisible(article, Instant.now())) {
            throw new BusinessException("Matéria não encontrada ou indisponível.");
        }
        if (!isArticleModuleActive(article)) {
            throw new ResourceNotFoundException("Matéria", "slug", slugOrId);
        }
        return article;
    }

    @Transactional(readOnly = true)
    public GetNewsResponseDto findAll(QueryNewsDto query) {
        int page = query.getPage() != null && query.getPage() > 0 ? query.getPage() : 1;
        int limit = query.getLimit() != null && query.getLimit() > 0 ? Math.min(50, query.getLimit()) : 10;

        boolean femaleActive = moduleService.isModuleActive("female");
        boolean youthActive = moduleService.isModuleActive("youth");
        boolean newsActive = moduleService.isModuleActive("news");

        boolean blockedByScope = (Boolean.TRUE.equals(query.getIsFemale()) && !femaleActive)
                || (Boolean.TRUE.equals(query.getIsYouth()) && !youthActive)
                || (!Boolean.TRUE.equals(query.getIsFemale()) && !Boolean.TRUE.equals(query.getIsYouth()) && !newsActive);

        if (blockedByScope) {
            return GetNewsResponseDto.builder()
                    .data(Collections.emptyList())
                    .total(0)
                    .page(page)
                    .limit(limit)
                    .totalPages(0)
                    .build();
        }

        Instant now = Instant.now();

        Specification<NewsArticle> spec = (root, q, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isTrue(root.get("isActive")));
            if (!femaleActive) {
                predicates.add(cb.isFalse(root.get("isFemale")));
            }
            if (!youthActive) {
                predicates.add(cb.isFalse(root.get("isYouth")));
            }

            Predicate publishedCond = cb.and(
                    cb.equal(root.get("status"), NewsStatus.PUBLISHED),
                    cb.lessThanOrEqualTo(root.get("publishedAt"), now)
            );
            Predicate scheduledCond = cb.and(
                    cb.equal(root.get("status"), NewsStatus.SCHEDULED),
                    cb.lessThanOrEqualTo(root.get("publishedAt"), now)
            );
            predicates.add(cb.or(publishedCond, scheduledCond));

            if (query.getCategory() != null && !query.getCategory().isBlank()) {
                String catParam = query.getCategory().trim().toLowerCase();
                try {
                    UUID catUuid = UUID.fromString(catParam);
                    predicates.add(cb.equal(root.get("category").get("id"), catUuid));
                } catch (IllegalArgumentException ex) {
                    predicates.add(cb.equal(cb.lower(root.get("category").get("slug")), catParam));
                }
            }

            if (query.getSearch() != null && !query.getSearch().isBlank()) {
                String pattern = "%" + query.getSearch().trim().toLowerCase() + "%";
                Predicate searchPred = cb.or(
                        cb.like(cb.lower(root.get("title")), pattern),
                        cb.like(cb.lower(root.get("subtitle")), pattern),
                        cb.like(cb.lower(root.get("summary")), pattern)
                );
                predicates.add(searchPred);
            }

            if (query.getIsFeatured() != null) {
                predicates.add(cb.equal(root.get("isFeatured"), query.getIsFeatured()));
            }

            if (query.getFeaturedSlot() != null) {
                predicates.add(cb.equal(root.get("featuredSlot"), query.getFeaturedSlot()));
            }

            if (query.getIsPinned() != null) {
                predicates.add(cb.equal(root.get("isPinned"), query.getIsPinned()));
            }

            if (query.getShowOnHomepage() != null) {
                predicates.add(cb.equal(root.get("showOnHomepage"), query.getShowOnHomepage()));
            }

            if (query.getIsYouth() != null) {
                predicates.add(cb.equal(root.get("isYouth"), query.getIsYouth()));
            }

            if (query.getIsFemale() != null) {
                predicates.add(cb.equal(root.get("isFemale"), query.getIsFemale()));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Sort sort = Sort.by(
                Sort.Order.desc("isPinned"),
                Sort.Order.desc("isFeatured"),
                Sort.Order.desc("publishedAt")
        );

        Page<NewsArticle> paged = articleRepository.findAll(spec, PageRequest.of(page - 1, limit, sort));

        List<NewsArticleDto> dtos = paged.getContent().stream()
                .map(NewsMapperHelper::mapArticle)
                .toList();

        return GetNewsResponseDto.builder()
                .data(dtos)
                .total(paged.getTotalElements())
                .page(page)
                .limit(limit)
                .totalPages(paged.getTotalPages() > 0 ? paged.getTotalPages() : 1)
                .build();
    }

    @Transactional
    public NewsArticleDto findBySlug(String slug) {
        String cleanSlug = slug.toLowerCase().trim();
        Instant now = Instant.now();

        NewsArticle article = articleRepository.findBySlugAndIsActiveTrue(cleanSlug).orElse(null);
        boolean isRedirect = false;

        if (article == null) {
            article = articleRepository.findByPreviousSlugNative("[\"" + cleanSlug + "\"]").orElse(null);
            if (article != null) isRedirect = true;
        }

        if (!isPubliclyVisible(article, now)) {
            throw new BusinessException("Matéria não encontrada ou indisponível.");
        }
        if (!isArticleModuleActive(article)) {
            throw new ResourceNotFoundException("Matéria", "slug", slug);
        }

        articleRepository.incrementViewsCount(article.getId());
        article.setViewsCount(article.getViewsCount() + 1);

        NewsArticleDto dto = NewsMapperHelper.mapArticle(article);
        if (isRedirect) {
            dto.setRedirectTo(article.getSlug());
        }
        return dto;
    }

    @Cacheable(value = "news_featured", key = "#limit", sync = true)
    @Transactional(readOnly = true)
    public List<NewsArticleDto> findFeatured(int limit) {
        int safeLimit = Math.max(1, Math.min(20, limit));
        Instant now = Instant.now();

        List<NewsArticle> mainArticles = articleRepository.findPublicBySlot(now, NewsFeaturedSlot.MAIN, PageRequest.of(0, 1));
        List<UUID> collectedIds = new ArrayList<>(mainArticles.stream().map(NewsArticle::getId).toList());

        List<NewsArticle> secondaryArticles = new ArrayList<>();
        if (collectedIds.size() < safeLimit) {
            secondaryArticles = articleRepository.findPublicBySlot(now, NewsFeaturedSlot.SECONDARY, PageRequest.of(0, safeLimit - collectedIds.size()));
            secondaryArticles.forEach(a -> collectedIds.add(a.getId()));
        }

        List<NewsArticle> remaining = new ArrayList<>();
        if (collectedIds.size() < safeLimit) {
            Collection<UUID> excluded = collectedIds.isEmpty() ? Collections.singleton(UUID.fromString("00000000-0000-0000-0000-000000000000")) : collectedIds;
            remaining = articleRepository.findRemainingFeatured(now, excluded, PageRequest.of(0, safeLimit - collectedIds.size()));
        }

        List<NewsArticle> combined = new ArrayList<>();
        combined.addAll(mainArticles);
        combined.addAll(secondaryArticles);
        combined.addAll(remaining);

        return combined.stream()
                .limit(safeLimit)
                .map(NewsMapperHelper::mapArticle)
                .toList();
    }

    @Cacheable(value = "news_categories", sync = true)
    @Transactional(readOnly = true)
    public List<NewsCategoryDto> findAllCategories() {
        return categoryRepository.findByIsActiveTrueOrderByDisplayOrderAscNameAsc().stream()
                .map(NewsMapperHelper::mapCategory)
                .toList();
    }

    @Transactional(readOnly = true)
    public PrevNextNewsResponseDto getPrevNext(String slug) {
        NewsArticle article = findActiveArticleBySlugOrId(slug);
        if (article.getPublishedAt() == null) {
            return PrevNextNewsResponseDto.builder().build();
        }

        Instant now = Instant.now();
        List<NewsArticle> prevList = articleRepository.findPreviousPublicArticle(now, article.getId(), article.getPublishedAt(), PageRequest.of(0, 1));
        List<NewsArticle> nextList = articleRepository.findNextPublicArticle(now, article.getId(), article.getPublishedAt(), PageRequest.of(0, 1));

        PrevNextNewsDto prevDto = prevList.isEmpty() ? null : PrevNextNewsDto.builder()
                .title(prevList.get(0).getTitle())
                .slug(prevList.get(0).getSlug())
                .coverImage(prevList.get(0).getCoverImage())
                .publishedAt(prevList.get(0).getPublishedAt())
                .build();

        PrevNextNewsDto nextDto = nextList.isEmpty() ? null : PrevNextNewsDto.builder()
                .title(nextList.get(0).getTitle())
                .slug(nextList.get(0).getSlug())
                .coverImage(nextList.get(0).getCoverImage())
                .publishedAt(nextList.get(0).getPublishedAt())
                .build();

        return PrevNextNewsResponseDto.builder()
                .previous(prevDto)
                .next(nextDto)
                .build();
    }
}
