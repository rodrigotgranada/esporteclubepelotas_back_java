package com.esporteclubepelotas.api.modules.news.service;

import com.esporteclubepelotas.api.common.websocket.PortalWebSocketHandler;
import com.esporteclubepelotas.api.modules.news.dto.CreateCategoryDto;
import com.esporteclubepelotas.api.modules.news.dto.NewsArticleDto;
import com.esporteclubepelotas.api.modules.news.dto.NewsCategoryDto;
import com.esporteclubepelotas.api.modules.news.dto.ShowcaseResponseDto;
import com.esporteclubepelotas.api.modules.news.dto.UpdateShowcaseDto;
import com.esporteclubepelotas.api.modules.news.entity.NewsCategory;
import com.esporteclubepelotas.api.modules.news.helper.NewsMapperHelper;
import com.esporteclubepelotas.api.modules.news.helper.NewsScheduledHelper;
import com.esporteclubepelotas.api.modules.news.helper.NewsShowcaseHelper;
import com.esporteclubepelotas.api.modules.news.helper.NewsSlugHelper;
import com.esporteclubepelotas.api.modules.news.repository.NewsArticleRepository;
import com.esporteclubepelotas.api.modules.news.repository.NewsCategoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class NewsAdminGovernanceService {

    private final NewsArticleRepository articleRepository;
    private final NewsCategoryRepository categoryRepository;
    private final PortalWebSocketHandler webSocketHandler;

    @Transactional
    @CacheEvict(value = {"news_featured", "news_categories"}, allEntries = true)
    public NewsCategoryDto createCategory(CreateCategoryDto dto) {
        String baseSlug = NewsSlugHelper.slugify(dto.getName());
        String slug = baseSlug;
        int counter = 1;
        while (categoryRepository.existsBySlug(slug)) {
            slug = baseSlug + "-" + counter++;
        }

        NewsCategory category = NewsCategory.builder()
                .name(dto.getName().trim())
                .slug(slug)
                .description(dto.getDescription() != null ? dto.getDescription().trim() : null)
                .isActive(true)
                .displayOrder(0)
                .build();

        NewsCategory saved = categoryRepository.save(category);
        return NewsMapperHelper.mapCategory(saved);
    }

    @Transactional(readOnly = true)
    public List<NewsCategoryDto> adminFindAllCategories() {
        return categoryRepository.findByIsActiveTrueOrderByDisplayOrderAscNameAsc().stream()
                .map(NewsMapperHelper::mapCategory)
                .toList();
    }

    @Transactional(readOnly = true)
    public ShowcaseResponseDto getShowcase() {
        return NewsShowcaseHelper.getShowcase(articleRepository);
    }

    @Transactional
    @CacheEvict(value = {"news_featured", "news_categories"}, allEntries = true)
    public void updateShowcase(UpdateShowcaseDto dto) {
        NewsShowcaseHelper.updateShowcase(articleRepository, dto);
        webSocketHandler.broadcastAfterCommit("news", "SHOWCASE_UPDATED", null, null);
    }

    @Transactional(readOnly = true)
    public NewsArticleDto getCurrentMain() {
        return NewsShowcaseHelper.getCurrentMain(articleRepository);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getScheduledArticles() {
        return NewsScheduledHelper.getScheduledArticles(articleRepository);
    }
}

