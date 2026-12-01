package com.esporteclubepelotas.api.modules.ai.tool.impl;

import com.esporteclubepelotas.api.modules.ai.tool.AgentTool;
import com.esporteclubepelotas.api.modules.ai.tool.ToolExecutionContext;
import com.esporteclubepelotas.api.modules.news.entity.NewsArticle;
import com.esporteclubepelotas.api.modules.news.repository.NewsArticleRepository;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class BuscarUltimasNoticiasTool implements AgentTool<BuscarUltimasNoticiasTool.Args> {

    private static final DateTimeFormatter BRT_FORMATTER =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm 'BRT'").withZone(ZoneId.of("America/Sao_Paulo"));

    private final NewsArticleRepository newsArticleRepository;

    @Data
    @NoArgsConstructor
    public static class Args {
        @Min(value = 1, message = "limit deve ser no mínimo 1.")
        @Max(value = 10, message = "limit deve ser no máximo 10.")
        private Integer limit = 5;
    }

    @Override
    public String name() {
        return "buscarUltimasNoticias";
    }

    @Override
    public Class<Args> argumentsType() {
        return Args.class;
    }

    @Override
    public String descriptionForLlm() {
        return "buscarUltimasNoticias({limit?: 1..10}): Lista as últimas notícias publicadas no portal oficial do Pelotas.";
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> execute(Args arguments, ToolExecutionContext context) {
        int limit = arguments.getLimit() != null ? arguments.getLimit() : 5;
        Page<NewsArticle> feed = newsArticleRepository.findPublicFeed(Instant.now(), PageRequest.of(0, limit));

        Map<String, Object> result = new HashMap<>();
        if (feed.isEmpty()) {
            result.put("found", false);
            result.put("message", "Nenhuma notícia publicada encontrada no portal no momento.");
            return result;
        }

        List<Map<String, Object>> articles = feed.getContent().stream()
                .map(article -> {
                    Map<String, Object> row = new HashMap<>();
                    row.put("title", article.getTitle());
                    row.put("subtitle", article.getSubtitle());
                    row.put("summary", article.getSummary());
                    row.put("slug", article.getSlug());
                    if (article.getCategory() != null) {
                        row.put("category", article.getCategory().getName());
                    }
                    if (article.getPublishedAt() != null) {
                        row.put("publishedAtBrt", BRT_FORMATTER.format(article.getPublishedAt()));
                    }
                    return row;
                })
                .toList();

        result.put("found", true);
        result.put("count", articles.size());
        result.put("articles", articles);
        return result;
    }
}
