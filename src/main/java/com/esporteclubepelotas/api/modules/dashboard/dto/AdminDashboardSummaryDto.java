package com.esporteclubepelotas.api.modules.dashboard.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminDashboardSummaryDto {

    private NewsSummary news;
    private NewsletterSummary newsletter;
    private MembershipSummary membership;
    private FootballSummary football;
    private CommercialSummary commercial;
    private NextMatchSummary nextMatch;
    private ActivePollSummary activePoll;
    private PortalStatusSummary portalStatus;
    private HeritageSummary heritage;
    private UserStatsSummary users;
    private List<RecentAuditItem> recentAuditLogs;
    private OwnerSystemHealthSummary ownerSystemHealth;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class NewsSummary {
        private long publishedCount;
        private long draftCount;
        private long scheduledCount;
        private long totalViews;
        private List<TopArticleItem> topArticles;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TopArticleItem {
        private String id;
        private String title;
        private String slug;
        private long viewsCount;
        private Instant publishedAt;
        private String categoryName;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class NewsletterSummary {
        private long activeSubscribersCount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MembershipSummary {
        private long activePlansCount;
        private long pendingLeadsCount;
        private long activeSociosCount;
        private long syncedMembersCacheCount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FootballSummary {
        private long activeAthletesCount;
        private long youthAthletesCount;
        private long femaleAthletesCount;
        private long activeChampionshipsCount;
        private long activeMatchesCount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CommercialSummary {
        private long activeSponsorsCount;
        private long activePromotionsCount;
        private String activePromotionTitle;
        private String activeCampaignName;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class NextMatchSummary {
        private String id;
        private String championshipName;
        private String opponentName;
        private String opponentLogoUrl;
        private String homeAway;
        private String stadiumName;
        private Instant matchDate;
        private String status;
        private Integer pelotasScore;
        private Integer opponentScore;
        private String broadcastChannel;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ActivePollSummary {
        private String id;
        private String title;
        private long totalVotes;
        private int optionsCount;
        private boolean onlyMembers;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PortalStatusSummary {
        private boolean publicAuthEnabled;
        private boolean newsletterIsActive;
        private long activeModulesCount;
        private long totalModulesCount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class HeritageSummary {
        private long idolsCount;
        private long timelineEventsCount;
        private long kitsCount;
        private long symbolsCount;
        private long transparencyDocsCount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UserStatsSummary {
        private long total;
        private long active;
        private long blocked;
        private long pending;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RecentAuditItem {
        private String id;
        private String action;
        private String module;
        private String actorName;
        private String actorRole;
        private String details;
        private Instant createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OwnerSystemHealthSummary {
        private String emailProvider;
        private long sentEmailsCount;
        private long failedEmailsCount;
        private boolean onboardingMode;
    }
}
