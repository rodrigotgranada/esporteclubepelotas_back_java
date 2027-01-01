package com.esporteclubepelotas.api.modules.dashboard.service;

import com.esporteclubepelotas.api.common.security.UserPrincipal;
import com.esporteclubepelotas.api.modules.audit.entity.AuditLogEntry;
import com.esporteclubepelotas.api.modules.audit.repository.AuditLogRepository;
import com.esporteclubepelotas.api.modules.dashboard.dto.AdminDashboardSummaryDto;
import com.esporteclubepelotas.api.modules.dashboard.dto.AdminDashboardSummaryDto.*;
import com.esporteclubepelotas.api.modules.emailsetting.model.EmailDeliveryStatus;
import com.esporteclubepelotas.api.modules.emailsetting.model.EmailProviderType;
import com.esporteclubepelotas.api.modules.emailsetting.repository.EmailDeliveryLogRepository;
import com.esporteclubepelotas.api.modules.emailsetting.service.EmailSettingService;
import com.esporteclubepelotas.api.modules.football.entity.AthleteGender;
import com.esporteclubepelotas.api.modules.football.entity.AthleteType;
import com.esporteclubepelotas.api.modules.football.repository.AthleteRepository;
import com.esporteclubepelotas.api.modules.idol.repository.IdolRepository;
import com.esporteclubepelotas.api.modules.kit.repository.ClubKitRepository;
import com.esporteclubepelotas.api.modules.match.entity.Match;
import com.esporteclubepelotas.api.modules.match.repository.ChampionshipRepository;
import com.esporteclubepelotas.api.modules.match.repository.MatchRepository;
import com.esporteclubepelotas.api.modules.membership.repository.EleventicketsMemberCacheRepository;
import com.esporteclubepelotas.api.modules.membership.repository.MembershipLeadRepository;
import com.esporteclubepelotas.api.modules.membership.repository.MembershipPlanRepository;
import com.esporteclubepelotas.api.modules.news.entity.NewsArticle;
import com.esporteclubepelotas.api.modules.news.entity.NewsStatus;
import com.esporteclubepelotas.api.modules.news.repository.NewsArticleRepository;
import com.esporteclubepelotas.api.modules.newsletter.repository.NewsletterSubscriberRepository;
import com.esporteclubepelotas.api.modules.poll.entity.PollOption;
import com.esporteclubepelotas.api.modules.poll.repository.PollRepository;
import com.esporteclubepelotas.api.modules.promotion.entity.Promotion;
import com.esporteclubepelotas.api.modules.promotion.repository.PromotionRepository;
import com.esporteclubepelotas.api.modules.setting.service.SettingService;
import com.esporteclubepelotas.api.modules.sponsor.repository.SponsorRepository;
import com.esporteclubepelotas.api.modules.symbol.repository.ClubSymbolRepository;
import com.esporteclubepelotas.api.modules.systemmodule.entity.SystemModule;
import com.esporteclubepelotas.api.modules.systemmodule.repository.SystemModuleRepository;
import com.esporteclubepelotas.api.modules.theme.entity.Theme;
import com.esporteclubepelotas.api.modules.theme.repository.ThemeRepository;
import com.esporteclubepelotas.api.modules.timeline.repository.TimelineEventRepository;
import com.esporteclubepelotas.api.modules.transparency.repository.TransparencyDocumentRepository;
import com.esporteclubepelotas.api.modules.user.entity.UserStatus;
import com.esporteclubepelotas.api.modules.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AdminDashboardService {

    private final NewsArticleRepository newsArticleRepository;
    private final NewsletterSubscriberRepository newsletterSubscriberRepository;
    private final MembershipPlanRepository membershipPlanRepository;
    private final MembershipLeadRepository membershipLeadRepository;
    private final EleventicketsMemberCacheRepository memberCacheRepository;
    private final AthleteRepository athleteRepository;
    private final ChampionshipRepository championshipRepository;
    private final MatchRepository matchRepository;
    private final SponsorRepository sponsorRepository;
    private final PromotionRepository promotionRepository;
    private final ThemeRepository themeRepository;
    private final PollRepository pollRepository;
    private final SettingService settingService;
    private final SystemModuleRepository systemModuleRepository;
    private final IdolRepository idolRepository;
    private final TimelineEventRepository timelineEventRepository;
    private final ClubKitRepository clubKitRepository;
    private final ClubSymbolRepository clubSymbolRepository;
    private final TransparencyDocumentRepository transparencyDocumentRepository;
    private final UserRepository userRepository;
    private final AuditLogRepository auditLogRepository;
    private final EmailSettingService emailSettingService;
    private final EmailDeliveryLogRepository emailDeliveryLogRepository;

    @Transactional(readOnly = true)
    public AdminDashboardSummaryDto getSummary(UserPrincipal principal) {
        boolean isOwner = principal != null && principal.hasRole("OWNER");
        boolean isSystemAdmin = isOwner || (principal != null && principal.hasRole("ADMIN"));

        boolean canNews = isSystemAdmin || hasModuleAccess(principal, "news", "youth", "female");
        boolean canNewsletter = isSystemAdmin || hasModuleAccess(principal, "newsletter");
        boolean canMembership = isSystemAdmin || hasModuleAccess(principal, "membership");
        boolean canFootball = isSystemAdmin || hasModuleAccess(principal, "football", "youth", "female", "matches");
        boolean canCommercial = isSystemAdmin || hasModuleAccess(principal, "sponsors", "promotions", "settings");
        boolean canMatch = isSystemAdmin || hasModuleAccess(principal, "matches", "football");
        boolean canPolls = isSystemAdmin || hasModuleAccess(principal, "polls");
        boolean canPortalHealth = isSystemAdmin || hasModuleAccess(principal, "settings", "store");
        boolean canHeritage = isSystemAdmin
                || (principal != null && principal.hasRole("EDITOR"))
                || hasModuleAccess(principal, "idols", "history", "kits", "symbols", "transparency", "stadium", "anthem");
        boolean canUsers = isSystemAdmin || hasModuleAccess(principal, "users");

        Instant now = Instant.now();

        return AdminDashboardSummaryDto.builder()
                .news(canNews ? buildNewsSummary() : null)
                .newsletter(canNewsletter ? NewsletterSummary.builder()
                        .activeSubscribersCount(newsletterSubscriberRepository.countByActiveTrue())
                        .build() : null)
                .membership(canMembership ? MembershipSummary.builder()
                        .activePlansCount(membershipPlanRepository.countByActiveTrueAndDeletedAtIsNull())
                        .pendingLeadsCount(membershipLeadRepository.countByStatus("PENDING"))
                        .activeSociosCount(userRepository.countByIsSocioTrue())
                        .syncedMembersCacheCount(memberCacheRepository.count())
                        .build() : null)
                .football(canFootball ? FootballSummary.builder()
                        .activeAthletesCount(athleteRepository.countByIsActiveTrue())
                        .youthAthletesCount(athleteRepository.countByIsActiveTrueAndAthleteType(AthleteType.YOUTH))
                        .femaleAthletesCount(athleteRepository.countByIsActiveTrueAndGender(AthleteGender.FEMALE))
                        .activeChampionshipsCount(championshipRepository.countByDeletedAtIsNullAndIsActiveTrue())
                        .activeMatchesCount(matchRepository.countByDeletedAtIsNull())
                        .build() : null)
                .commercial(canCommercial ? buildCommercialSummary(now) : null)
                .nextMatch(canMatch ? buildNextMatchSummary(now) : null)
                .activePoll(canPolls ? buildActivePollSummary() : null)
                .portalStatus(canPortalHealth ? buildPortalStatusSummary() : null)
                .heritage(canHeritage ? HeritageSummary.builder()
                        .idolsCount(idolRepository.countByIsActiveTrue())
                        .timelineEventsCount(timelineEventRepository.countByIsActiveTrue())
                        .kitsCount(clubKitRepository.countByIsActiveTrueAndDeletedAtIsNull())
                        .symbolsCount(clubSymbolRepository.countByIsActiveTrueAndDeletedAtIsNull())
                        .transparencyDocsCount(transparencyDocumentRepository.countByPublishedTrue())
                        .build() : null)
                .users(canUsers ? buildUserStatsSummary() : null)
                .recentAuditLogs(isSystemAdmin ? buildRecentAuditLogs() : null)
                .ownerSystemHealth(isOwner ? buildOwnerSystemHealth() : null)
                .build();
    }

    private boolean hasModuleAccess(UserPrincipal principal, String... slugs) {
        if (principal == null) return false;
        List<String> perms = principal.getPermissions();
        if (perms != null && perms.contains("*")) return true;
        for (String slug : slugs) {
            if (slug == null || slug.isBlank()) continue;
            String s = slug.trim().toLowerCase(java.util.Locale.ROOT);
            if (principal.hasRole(s.toUpperCase(java.util.Locale.ROOT))) {
                return true;
            }
            if (perms != null && (perms.contains(s + ".read")
                    || perms.contains(s + ".view")
                    || perms.contains(s + ".create")
                    || perms.contains(s + ".update")
                    || perms.contains(s + ".delete")
                    || perms.contains(s + ".manage")
                    || ("history".equals(s) && perms.contains("timeline.manage")))) {
                return true;
            }
        }
        return false;
    }

    private NewsSummary buildNewsSummary() {
        List<TopArticleItem> topArticles = newsArticleRepository.findTopReadPublished(PageRequest.of(0, 5))
                .stream()
                .map(this::toTopArticle)
                .toList();

        return NewsSummary.builder()
                .publishedCount(newsArticleRepository.countByIsActiveTrueAndStatus(NewsStatus.PUBLISHED))
                .draftCount(newsArticleRepository.countByIsActiveTrueAndStatus(NewsStatus.DRAFT))
                .scheduledCount(newsArticleRepository.countByIsActiveTrueAndStatus(NewsStatus.SCHEDULED))
                .totalViews(newsArticleRepository.sumActiveViewsCount())
                .topArticles(topArticles)
                .build();
    }

    private TopArticleItem toTopArticle(NewsArticle article) {
        return TopArticleItem.builder()
                .id(article.getId() != null ? article.getId().toString() : null)
                .title(article.getTitle())
                .slug(article.getSlug())
                .viewsCount(article.getViewsCount())
                .publishedAt(article.getPublishedAt() != null ? article.getPublishedAt() : article.getCreatedAt())
                .categoryName(article.getCategory() != null ? article.getCategory().getName() : null)
                .build();
    }

    private CommercialSummary buildCommercialSummary(Instant now) {
        Promotion activePromotion = promotionRepository.findFirstByIsActiveTrueAndIsDeletedFalseOrderByUpdatedAtDesc().orElse(null);
        List<Theme> campaigns = themeRepository.findActiveCampaigns(now);
        String campaignName = campaigns.isEmpty() ? null : campaigns.get(0).getName();

        return CommercialSummary.builder()
                .activeSponsorsCount(sponsorRepository.countByActiveTrueAndDeletedAtIsNull())
                .activePromotionsCount(promotionRepository.countByIsActiveTrueAndIsDeletedFalse())
                .activePromotionTitle(activePromotion != null ? activePromotion.getTitle() : null)
                .activeCampaignName(campaignName)
                .build();
    }

    private NextMatchSummary buildNextMatchSummary(Instant now) {
        Match match = matchRepository.findNextMatch(now).orElse(null);
        if (match == null) {
            return null;
        }
        return NextMatchSummary.builder()
                .id(match.getId() != null ? match.getId().toString() : null)
                .championshipName(match.getChampionship() != null ? match.getChampionship().getName() : null)
                .opponentName(match.getOpponentName())
                .opponentLogoUrl(match.getOpponentLogoUrl())
                .homeAway(match.getHomeAway() != null ? match.getHomeAway().name() : null)
                .stadiumName(match.getStadiumName())
                .matchDate(match.getMatchDate())
                .status(match.getStatus() != null ? match.getStatus().name() : null)
                .pelotasScore(match.getPelotasScore())
                .opponentScore(match.getOpponentScore())
                .broadcastChannel(match.getBroadcastChannel())
                .build();
    }

    private ActivePollSummary buildActivePollSummary() {
        return pollRepository.findFirstActive()
                .map(poll -> {
                    long totalVotes = poll.getOptions() != null
                            ? poll.getOptions().stream().mapToLong(o -> o.getVotesCount() != null ? o.getVotesCount() : 0).sum()
                            : 0L;
                    return ActivePollSummary.builder()
                            .id(poll.getId() != null ? poll.getId().toString() : null)
                            .title(poll.getTitle())
                            .totalVotes(totalVotes)
                            .optionsCount(poll.getOptions() != null ? poll.getOptions().size() : 0)
                            .onlyMembers(poll.isOnlyMembers())
                            .build();
                })
                .orElse(null);
    }

    private PortalStatusSummary buildPortalStatusSummary() {
        var settings = settingService.getSettings();
        List<SystemModule> modules = systemModuleRepository.findAll();
        long activeCount = modules.stream().filter(SystemModule::isActive).count();

        return PortalStatusSummary.builder()
                .publicAuthEnabled(!Boolean.FALSE.equals(settings.getPublicAuthEnabled()))
                .newsletterIsActive(!Boolean.FALSE.equals(settings.getNewsletterIsActive()))
                .activeModulesCount(activeCount)
                .totalModulesCount(modules.size())
                .build();
    }

    private UserStatsSummary buildUserStatsSummary() {
        return UserStatsSummary.builder()
                .total(userRepository.count())
                .active(userRepository.countByIsActiveTrueAndStatus(UserStatus.ACTIVE))
                .blocked(userRepository.countByStatus(UserStatus.BLOCKED))
                .pending(userRepository.countByStatus(UserStatus.PENDING))
                .build();
    }

    private List<RecentAuditItem> buildRecentAuditLogs() {
        return auditLogRepository.findTop8ByOrderByCreatedAtDesc()
                .stream()
                .map(this::toAuditItem)
                .toList();
    }

    private RecentAuditItem toAuditItem(AuditLogEntry entry) {
        return RecentAuditItem.builder()
                .id(entry.getId())
                .action(entry.getAction())
                .module(entry.getModule())
                .actorName(entry.getActorName())
                .actorRole(entry.getActorRole())
                .details(entry.getDetails())
                .createdAt(entry.getCreatedAt())
                .build();
    }

    private OwnerSystemHealthSummary buildOwnerSystemHealth() {
        var resolved = emailSettingService.getResolvedConfig();
        String provider = resolved != null && resolved.provider() != null
                ? resolved.provider().name()
                : EmailProviderType.MOCK.name();
        String fromEmail = resolved != null && resolved.fromEmail() != null
                ? resolved.fromEmail().trim().toLowerCase(Locale.ROOT)
                : "";
        boolean onboardingMode = EmailProviderType.RESEND.name().equals(provider)
                && fromEmail.endsWith("@resend.dev");

        return OwnerSystemHealthSummary.builder()
                .emailProvider(provider)
                .sentEmailsCount(emailDeliveryLogRepository.countByStatus(EmailDeliveryStatus.SENT))
                .failedEmailsCount(emailDeliveryLogRepository.countByStatus(EmailDeliveryStatus.FAILED))
                .onboardingMode(onboardingMode)
                .build();
    }
}
