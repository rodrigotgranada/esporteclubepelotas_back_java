package com.esporteclubepelotas.api.modules.news.helper;

import com.esporteclubepelotas.api.modules.news.dto.*;
import com.esporteclubepelotas.api.modules.news.entity.NewsArticle;
import com.esporteclubepelotas.api.modules.news.entity.NewsCategory;
import com.esporteclubepelotas.api.modules.user.entity.User;

public final class NewsMapperHelper {

    private NewsMapperHelper() {}

    public static NewsCategoryDto mapCategory(NewsCategory category) {
        if (category == null) return null;
        String idStr = category.getId() != null ? category.getId().toString() : null;
        return NewsCategoryDto.builder()
                .id(idStr)
                .mongoId(idStr)
                .name(category.getName())
                .slug(category.getSlug())
                .description(category.getDescription())
                .isActive(category.isActive())
                .order(category.getDisplayOrder())
                .createdAt(category.getCreatedAt())
                .updatedAt(category.getUpdatedAt())
                .build();
    }

    public static NewsArticleAuthorDto mapAuthor(User author) {
        if (author == null) return null;
        String idStr = author.getId() != null ? author.getId().toString() : null;
        String roleName = author.getRole() != null ? author.getRole().getName() : "USER";
        return NewsArticleAuthorDto.builder()
                .id(idStr)
                .mongoId(idStr)
                .firstName(author.getFirstName())
                .lastName(author.getLastName())
                .avatar(author.getAvatarUrl())
                .avatarUrl(author.getAvatarUrl())
                .role(roleName)
                .build();
    }

    public static NewsArticleDto mapArticle(NewsArticle article) {
        if (article == null) return null;
        String idStr = article.getId() != null ? article.getId().toString() : null;

        return NewsArticleDto.builder()
                .id(idStr)
                .mongoId(idStr)
                .title(article.getTitle())
                .subtitle(article.getSubtitle())
                .slug(article.getSlug())
                .previousSlugs(article.getPreviousSlugs())
                .coverImage(article.getCoverImage())
                .coverCaption(article.getCoverCaption())
                .content(article.getContent())
                .summary(article.getSummary())
                .category(mapCategory(article.getCategory()))
                .tags(article.getTags())
                .status(article.getStatus())
                .isFeatured(article.isFeatured())
                .featuredSlot(article.getFeaturedSlot())
                .isPinned(article.isPinned())
                .showOnHomepage(article.isShowOnHomepage())
                .isYouth(article.isYouth())
                .isFemale(article.isFemale())
                .reporterName(article.getReporterName())
                .photographerName(article.getPhotographerName())
                .author(mapAuthor(article.getAuthor()))
                .publishedAt(article.getPublishedAt())
                .gallery(article.getGallery())
                .youtubeVideoUrl(article.getYoutubeVideoUrl())
                .viewsCount(article.getViewsCount())
                .sendNewsletter(article.isSendNewsletter())
                .newsletterSentAt(article.getNewsletterSentAt())
                .lastEditedBy(mapAuthor(article.getLastEditedBy()))
                .isActive(article.isActive())
                .createdAt(article.getCreatedAt())
                .updatedAt(article.getUpdatedAt())
                .build();
    }
}
