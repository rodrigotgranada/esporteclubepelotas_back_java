package com.esporteclubepelotas.api.modules.news.repository;

import com.esporteclubepelotas.api.modules.news.entity.NewsArticle;
import com.esporteclubepelotas.api.modules.news.entity.NewsFeaturedSlot;
import com.esporteclubepelotas.api.modules.news.entity.NewsStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface NewsArticleRepository extends JpaRepository<NewsArticle, UUID>, JpaSpecificationExecutor<NewsArticle> {

    @Override
    @EntityGraph(attributePaths = {"category", "author", "author.role", "lastEditedBy", "lastEditedBy.role"})
    Page<NewsArticle> findAll(Specification<NewsArticle> spec, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {"category", "author", "author.role", "lastEditedBy", "lastEditedBy.role"})
    Optional<NewsArticle> findById(UUID id);

    @EntityGraph(attributePaths = {"category", "author", "author.role", "lastEditedBy", "lastEditedBy.role"})
    Optional<NewsArticle> findBySlugAndIsActiveTrue(String slug);

    Optional<NewsArticle> findBySlug(String slug);

    boolean existsBySlug(String slug);

    boolean existsBySlugAndIdNot(String slug, UUID id);

    @Query(value = "SELECT * FROM news_articles a WHERE a.is_active = true AND a.previous_slugs @> CAST(:slugJson AS jsonb) LIMIT 1", nativeQuery = true)
    Optional<NewsArticle> findByPreviousSlugNative(@Param("slugJson") String slugJson);

    @EntityGraph(attributePaths = {"category", "author", "author.role"})
    @Query("SELECT a FROM NewsArticle a WHERE a.isActive = true AND " +
            "((a.status = 'PUBLISHED' AND a.publishedAt <= :now) OR " +
            " (a.status = 'SCHEDULED' AND a.publishedAt <= :now)) " +
            "ORDER BY a.isPinned DESC, a.isFeatured DESC, a.publishedAt DESC")
    Page<NewsArticle> findPublicFeed(@Param("now") Instant now, Pageable pageable);

    @EntityGraph(attributePaths = {"category", "author", "author.role"})
    @Query("SELECT a FROM NewsArticle a WHERE a.isActive = true AND " +
            "((a.status = 'PUBLISHED' AND a.publishedAt <= :now) OR " +
            " (a.status = 'SCHEDULED' AND a.publishedAt <= :now)) AND " +
            "a.featuredSlot = :slot AND a.showOnHomepage = true " +
            "ORDER BY a.publishedAt DESC")
    List<NewsArticle> findPublicBySlot(@Param("now") Instant now, @Param("slot") NewsFeaturedSlot slot, Pageable pageable);

    @EntityGraph(attributePaths = {"category", "author", "author.role"})
    @Query("SELECT a FROM NewsArticle a WHERE a.isActive = true AND " +
            "((a.status = 'PUBLISHED' AND a.publishedAt <= :now) OR " +
            " (a.status = 'SCHEDULED' AND a.publishedAt <= :now)) AND " +
            "a.isFeatured = true AND a.showOnHomepage = true AND a.id NOT IN :excludedIds " +
            "ORDER BY a.publishedAt DESC")
    List<NewsArticle> findRemainingFeatured(
            @Param("now") Instant now,
            @Param("excludedIds") Collection<UUID> excludedIds,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"category", "author", "author.role"})
    @Query("SELECT a FROM NewsArticle a WHERE a.isActive = true AND " +
            "((a.status = 'PUBLISHED' AND a.publishedAt <= :now) OR " +
            " (a.status = 'SCHEDULED' AND a.publishedAt <= :now)) AND " +
            "a.category.id = :categoryId AND a.id != :articleId " +
            "ORDER BY a.publishedAt DESC")
    List<NewsArticle> findRelatedArticles(
            @Param("now") Instant now,
            @Param("categoryId") UUID categoryId,
            @Param("articleId") UUID articleId,
            Pageable pageable
    );

    @Query("SELECT a FROM NewsArticle a WHERE a.isActive = true AND " +
            "((a.status = 'PUBLISHED' AND a.publishedAt <= :now) OR " +
            " (a.status = 'SCHEDULED' AND a.publishedAt <= :now)) AND " +
            "a.id != :currentId AND a.publishedAt < :currentPublishedAt " +
            "ORDER BY a.publishedAt DESC")
    List<NewsArticle> findPreviousPublicArticle(
            @Param("now") Instant now,
            @Param("currentId") UUID currentId,
            @Param("currentPublishedAt") Instant currentPublishedAt,
            Pageable pageable
    );

    @Query("SELECT a FROM NewsArticle a WHERE a.isActive = true AND " +
            "((a.status = 'PUBLISHED' AND a.publishedAt <= :now) OR " +
            " (a.status = 'SCHEDULED' AND a.publishedAt <= :now)) AND " +
            "a.id != :currentId AND a.publishedAt > :currentPublishedAt " +
            "ORDER BY a.publishedAt ASC")
    List<NewsArticle> findNextPublicArticle(
            @Param("now") Instant now,
            @Param("currentId") UUID currentId,
            @Param("currentPublishedAt") Instant currentPublishedAt,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"category", "author", "author.role"})
    List<NewsArticle> findByIsActiveTrueAndStatusAndPublishedAtGreaterThanOrderByPublishedAtAsc(
            NewsStatus status,
            Instant now
    );

    @EntityGraph(attributePaths = {"category", "author", "author.role"})
    @Query("SELECT a FROM NewsArticle a WHERE a.isActive = true AND a.status = 'PUBLISHED' AND a.featuredSlot = 'MAIN' ORDER BY a.publishedAt DESC")
    List<NewsArticle> findCurrentPublishedMainList(Pageable pageable);

    default Optional<NewsArticle> findCurrentPublishedMain() {
        return findCurrentPublishedMainList(PageRequest.of(0, 1)).stream().findFirst();
    }

    @EntityGraph(attributePaths = {"category", "author", "author.role"})
    @Query("SELECT a FROM NewsArticle a WHERE a.isActive = true AND a.status = 'PUBLISHED' AND a.featuredSlot = 'SECONDARY' ORDER BY a.publishedAt DESC")
    List<NewsArticle> findPublishedSecondary(Pageable pageable);

    @EntityGraph(attributePaths = {"category", "author", "author.role"})
    @Query("SELECT a FROM NewsArticle a WHERE a.isActive = true AND a.status = 'PUBLISHED' AND a.id NOT IN :excludedIds ORDER BY a.publishedAt DESC")
    List<NewsArticle> findPublishedAvailable(@Param("excludedIds") Collection<UUID> excludedIds, Pageable pageable);

    @Modifying
    @Query("UPDATE NewsArticle a SET a.featuredSlot = 'NONE', a.isFeatured = false WHERE a.featuredSlot = 'MAIN' AND a.isActive = true AND a.id != :exceptId")
    void clearOtherMainSlots(@Param("exceptId") UUID exceptId);

    @Modifying
    @Query("UPDATE NewsArticle a SET a.featuredSlot = 'NONE', a.isFeatured = false WHERE a.featuredSlot = 'MAIN' AND a.isActive = true")
    void clearAllMainSlots();

    @Modifying
    @Query("UPDATE NewsArticle a SET a.featuredSlot = 'NONE', a.isFeatured = false WHERE a.featuredSlot IN ('MAIN', 'SECONDARY') AND a.isActive = true AND a.id NOT IN :keepIds")
    void clearSlotsExcept(@Param("keepIds") Collection<UUID> keepIds);

    @Modifying
    @Query("UPDATE NewsArticle a SET a.featuredSlot = 'SECONDARY', a.isFeatured = true WHERE a.id IN :ids AND a.isActive = true")
    void setSecondarySlots(@Param("ids") Collection<UUID> ids);

    boolean existsByIsActiveTrueAndStatusAndPublishedAtLessThanEqual(NewsStatus status, Instant now);

    @EntityGraph(attributePaths = {"category"})
    @Query("SELECT a FROM NewsArticle a WHERE a.isActive = true AND a.status = 'SCHEDULED' AND a.publishedAt <= :now AND a.sendNewsletter = true AND a.newsletterSentAt IS NULL")
    List<NewsArticle> findDueScheduledNewsletterArticles(@Param("now") Instant now);

    @Modifying
    @Query("UPDATE NewsArticle a SET a.status = 'PUBLISHED' WHERE a.status = 'SCHEDULED' AND a.publishedAt <= :now AND a.isActive = true")
    int publishScheduledArticles(@Param("now") Instant now);

    @Modifying
    @Query("UPDATE NewsArticle a SET a.viewsCount = a.viewsCount + 1 WHERE a.id = :id")
    void incrementViewsCount(@Param("id") UUID id);

    @EntityGraph(attributePaths = {"category"})
    @Query("SELECT a FROM NewsArticle a WHERE a.isActive = true AND " +
            "((a.status = 'PUBLISHED' AND a.publishedAt <= :now) OR " +
            " (a.status = 'SCHEDULED' AND a.publishedAt <= :now)) AND " +
            "(:allowYouth = true OR a.isYouth = false) AND " +
            "(:allowFemale = true OR a.isFemale = false) AND " +
            "(LOWER(a.title) LIKE :pattern ESCAPE '!' OR " +
            " LOWER(COALESCE(a.subtitle, '')) LIKE :pattern ESCAPE '!' OR " +
            " LOWER(COALESCE(a.summary, '')) LIKE :pattern ESCAPE '!') " +
            "ORDER BY a.publishedAt DESC")
    List<NewsArticle> searchPublicArticles(
            @Param("now") Instant now,
            @Param("pattern") String pattern,
            @Param("allowYouth") boolean allowYouth,
            @Param("allowFemale") boolean allowFemale,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"category"})
    @Query("SELECT a FROM NewsArticle a WHERE a.isActive = true AND a.status = 'PUBLISHED' ORDER BY a.viewsCount DESC, a.publishedAt DESC")
    List<NewsArticle> findTopReadPublished(Pageable pageable);

    long countByIsActiveTrueAndStatus(NewsStatus status);

    @Query("SELECT COALESCE(SUM(a.viewsCount), 0) FROM NewsArticle a WHERE a.isActive = true")
    long sumActiveViewsCount();
}
