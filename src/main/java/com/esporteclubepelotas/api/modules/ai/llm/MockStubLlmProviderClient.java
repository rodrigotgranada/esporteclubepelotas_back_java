package com.esporteclubepelotas.api.modules.ai.llm;

import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.*;

@Component
public class MockStubLlmProviderClient implements LlmProviderClient {

    private static final String MODEL_NAME = "lobao-mock-stub-1.0";

    @Override
    public String providerKey() {
        return "mock";
    }

    @Override
    public LlmResponse planAction(LlmRequest request) {
        String normalized = normalize(request.getUserPrompt());
        int inputTokens = estimateTokens(request.getUserPrompt()) + 65;

        if (normalized.contains("rascunho") || normalized.contains("resumo") || normalized.contains("pos-jogo")) {
            Map<String, Object> args = new HashMap<>();
            if (request.getMetadata() != null && request.getMetadata().get("matchId") != null) {
                args.put("matchId", request.getMetadata().get("matchId").toString());
            }
            if (request.getMetadata() != null && request.getMetadata().get("categoryId") != null) {
                args.put("categoryId", request.getMetadata().get("categoryId").toString());
            }
            args.put("tone", "INSTITUCIONAL");
            return toolCallResponse("gerarRascunhoResumoJogo", args, inputTokens, 32, 18L);
        }

        if (normalized.contains("lance") || normalized.contains("minuto a minuto")
                || normalized.contains("gol") || normalized.contains("placar")) {
            Map<String, Object> args = new HashMap<>();
            if (request.getMetadata() != null && request.getMetadata().get("matchId") != null) {
                args.put("matchId", request.getMetadata().get("matchId").toString());
            }
            args.put("limit", 10);
            return toolCallResponse("buscarUltimosLancesPartida", args, inputTokens, 28, 16L);
        }

        if (normalized.contains("elenco") || normalized.contains("jogador")
                || normalized.contains("atleta") || normalized.contains("tecnico")) {
            Map<String, Object> args = new HashMap<>();
            if (normalized.contains("feminin")) {
                args.put("category", "FEMININE");
            } else if (normalized.contains("sub-20") || normalized.contains("sub20") || normalized.contains("base")) {
                args.put("category", "SUB_20");
            } else {
                args.put("category", "PROFESSIONAL");
            }
            return toolCallResponse("buscarElencoAtual", args, inputTokens, 26, 15L);
        }

        if (normalized.contains("proximo") || normalized.contains("jogo")
                || normalized.contains("partida") || normalized.contains("horario")
                || normalized.contains("quando joga")) {
            return toolCallResponse("buscarProximoJogo", Map.of(), inputTokens, 20, 14L);
        }

        if (normalized.contains("boca do lobo") || normalized.contains("estadio")
                || normalized.contains("endereco") || normalized.contains("onde fica")
                || normalized.contains("capacidade") || normalized.contains("gramado")) {
            return toolCallResponse("buscarInfoEstadio", Map.of(), inputTokens, 20, 14L);
        }

        if (normalized.contains("socio") || normalized.contains("plano")
                || normalized.contains("mensalidade") || normalized.contains("associar")) {
            return toolCallResponse("buscarPlanosSocio", Map.of(), inputTokens, 20, 14L);
        }

        if (normalized.contains("noticia") || normalized.contains("materia")
                || normalized.contains("novidade")) {
            return toolCallResponse("buscarUltimasNoticias", Map.of("limit", 5), inputTokens, 22, 15L);
        }

        if (normalized.contains("cor") || normalized.contains("azul") || normalized.contains("amarelo")
                || normalized.contains("mascote") || normalized.contains("simbolo")
                || normalized.contains("escudo") || normalized.contains("bandeira")
                || normalized.contains("hino") || normalized.contains("historia")
                || normalized.contains("fundacao") || normalized.contains("titulo")) {
            return toolCallResponse("buscarIdentidadeClube", Map.of(), inputTokens, 20, 14L);
        }

        String directReply = "Sou o Assistente do Lobão! Posso consultar no portal oficial o próximo jogo, "
                + "os lances do minuto a minuto, o elenco, o Estádio Boca do Lobo, planos de sócio e últimas notícias do Pelotas.";
        return LlmResponse.builder()
                .answerText(directReply)
                .inputTokens(inputTokens)
                .outputTokens(estimateTokens(directReply))
                .ttftMs(14L)
                .modelName(MODEL_NAME)
                .providerName(providerKey())
                .build();
    }

    @Override
    public LlmResponse composeGroundedAnswer(LlmRequest request, String toolName, Map<String, Object> toolResult) {
        String answer = formatGroundedSummary(toolName, toolResult);
        int inputTokens = estimateTokens(request.getUserPrompt()) + estimateTokens(String.valueOf(toolResult)) + 50;
        int outputTokens = estimateTokens(answer);

        return LlmResponse.builder()
                .answerText(answer)
                .toolCallName(toolName)
                .inputTokens(inputTokens)
                .outputTokens(outputTokens)
                .ttftMs(22L)
                .modelName(MODEL_NAME)
                .providerName(providerKey())
                .build();
    }

    private LlmResponse toolCallResponse(
            String toolName,
            Map<String, Object> args,
            int inputTokens,
            int outputTokens,
            long ttftMs
    ) {
        return LlmResponse.builder()
                .toolCallName(toolName)
                .toolArguments(args)
                .inputTokens(inputTokens)
                .outputTokens(outputTokens)
                .ttftMs(ttftMs)
                .modelName(MODEL_NAME)
                .providerName(providerKey())
                .build();
    }

    @SuppressWarnings("unchecked")
    private String formatGroundedSummary(String toolName, Map<String, Object> result) {
        if (result == null || result.isEmpty()) {
            return "Não encontrei dados oficiais disponíveis para responder com precisão no momento.";
        }

        if ("buscarProximoJogo".equals(toolName)) {
            if (!Boolean.TRUE.equals(result.get("found"))) {
                return String.valueOf(result.getOrDefault("message", "Nenhum próximo jogo agendado no momento."));
            }
            return String.format(
                    "Próximo compromisso do Lobo: Pelotas x %s (%s), em %s, Estádio %s, válido por %s (%s). Status: %s.",
                    result.getOrDefault("opponentName", "Adversário"),
                    result.getOrDefault("homeAway", "HOME"),
                    result.getOrDefault("matchDateBrt", "a definir"),
                    result.getOrDefault("stadiumName", "Boca do Lobo"),
                    result.getOrDefault("championshipName", "Campeonato Oficial"),
                    result.getOrDefault("roundName", "Rodada"),
                    result.getOrDefault("status", "SCHEDULED")
            );
        }

        if ("buscarUltimosLancesPartida".equals(toolName)) {
            if (!Boolean.TRUE.equals(result.get("found"))) {
                return String.valueOf(result.getOrDefault("message", "Nenhuma partida encontrada para consultar lances."));
            }
            List<Map<String, Object>> events = result.get("events") instanceof List<?> list
                    ? (List<Map<String, Object>>) list
                    : List.of();
            String header = String.format(
                    "Partida: Pelotas %s x %s %s (%s). Total de lances retornados: %d.",
                    result.getOrDefault("pelotasScore", 0),
                    result.getOrDefault("opponentScore", 0),
                    result.getOrDefault("opponentName", "Adversário"),
                    result.getOrDefault("status", ""),
                    events.size()
            );
            if (events.isEmpty()) {
                return header + " Ainda não há lances registrados na súmula.";
            }
            StringBuilder sb = new StringBuilder(header);
            int maxShow = Math.min(3, events.size());
            for (int i = 0; i < maxShow; i++) {
                Map<String, Object> ev = events.get(i);
                sb.append(" [").append(ev.getOrDefault("minute", 0)).append("' ")
                        .append(ev.getOrDefault("title", "")).append("]");
            }
            return sb.toString();
        }

        if ("buscarElencoAtual".equals(toolName)) {
            if (!Boolean.TRUE.equals(result.get("found"))) {
                return String.valueOf(result.getOrDefault("message", "Nenhum elenco ativo encontrado para essa categoria."));
            }
            List<Map<String, Object>> athletes = result.get("athletes") instanceof List<?> list
                    ? (List<Map<String, Object>>) list
                    : List.of();
            StringBuilder sb = new StringBuilder(String.format(
                    "Elenco %s (%s)\nTécnico: %s\nAtletas relacionados (%s):",
                    result.getOrDefault("squadName", "Oficial"),
                    result.getOrDefault("year", ""),
                    result.getOrDefault("coachName", "Comissão Técnica"),
                    result.getOrDefault("athleteCount", athletes.size())
            ));
            if (athletes.isEmpty()) {
                sb.append("\nNenhum atleta cadastrado no momento.");
            } else {
                for (Map<String, Object> athlete : athletes) {
                    String name = String.valueOf(athlete.getOrDefault("name", "Atleta"));
                    Object jersey = athlete.get("jerseyNumber");
                    Object rawPosition = athlete.get("position");
                    String pos = rawPosition != null && !String.valueOf(rawPosition).isBlank()
                            ? String.valueOf(rawPosition)
                            : translateSector(String.valueOf(athlete.getOrDefault("sector", "")));
                    sb.append("\n• ");
                    if (jersey != null) {
                        sb.append("#").append(jersey).append(" ");
                    }
                    sb.append(name);
                    if (!pos.isBlank()) {
                        sb.append(" (").append(pos).append(")");
                    }
                }
            }
            return sb.toString();
        }

        if ("gerarRascunhoResumoJogo".equals(toolName)) {
            return String.format(
                    "Rascunho pós-jogo gerado com sucesso (ação %s, status %s): \"%s\". Aguardando aprovação humana antes de criar a matéria no portal.",
                    result.getOrDefault("actionId", ""),
                    result.getOrDefault("status", "AGUARDANDO_APROVACAO"),
                    result.getOrDefault("proposedTitle", "")
            );
        }

        if ("buscarInfoEstadio".equals(toolName)) {
            if (!Boolean.TRUE.equals(result.get("found"))) {
                return String.valueOf(result.getOrDefault("message", "Informações do Estádio Boca do Lobo indisponíveis."));
            }
            return String.format(
                    "%s\nEndereço: %s\nCapacidade: %s\nInauguração: %s\nDimensões do gramado: %s",
                    result.getOrDefault("title", "Estádio Boca do Lobo"),
                    result.getOrDefault("address", "Não informado"),
                    result.getOrDefault("capacity", "Não informada"),
                    result.getOrDefault("inaugurationDate", "Não informada"),
                    result.getOrDefault("pitchDimensions", "Não informadas")
            );
        }

        if ("buscarPlanosSocio".equals(toolName)) {
            if (!Boolean.TRUE.equals(result.get("found"))) {
                return String.valueOf(result.getOrDefault("message", "Nenhum plano de sócio ativo encontrado."));
            }
            List<Map<String, Object>> plans = result.get("plans") instanceof List<?> list
                    ? (List<Map<String, Object>>) list
                    : List.of();
            StringBuilder sb = new StringBuilder(String.format("Planos de sócio-torcedor ativos (%d):", plans.size()));
            for (Map<String, Object> plan : plans) {
                sb.append("\n• ").append(plan.getOrDefault("name", "Plano"))
                        .append(" — R$ ").append(plan.getOrDefault("priceBrl", "0"))
                        .append(" (").append(plan.getOrDefault("billingPeriod", "MENSAL")).append(")");
            }
            return sb.toString();
        }

        if ("buscarUltimasNoticias".equals(toolName)) {
            if (!Boolean.TRUE.equals(result.get("found"))) {
                return String.valueOf(result.getOrDefault("message", "Nenhuma notícia publicada encontrada."));
            }
            List<Map<String, Object>> articles = result.get("articles") instanceof List<?> list
                    ? (List<Map<String, Object>>) list
                    : List.of();
            StringBuilder sb = new StringBuilder(String.format("Últimas notícias do Pelotas (%d):", articles.size()));
            for (Map<String, Object> article : articles) {
                sb.append("\n• ").append(article.getOrDefault("title", ""));
                if (article.get("publishedAtBrt") != null) {
                    sb.append(" (").append(article.get("publishedAtBrt")).append(")");
                }
            }
            return sb.toString();
        }

        if ("buscarIdentidadeClube".equals(toolName)) {
            return String.format(
                    "%s (%s) — Fundação: %s.\nCores oficiais: %s.",
                    result.getOrDefault("clubName", "Esporte Clube Pelotas"),
                    result.getOrDefault("nickname", "Lobão / Áureo-Cerúleo"),
                    result.getOrDefault("foundedAt", "11 de outubro de 1908"),
                    result.getOrDefault("officialColors", "Azul Cerúleo e Amarelo Ouro")
            );
        }

        return "Consulta determinística concluída com dados oficiais do Esporte Clube Pelotas.";
    }

    private String translateSector(String sector) {
        if (sector == null || sector.isBlank()) return "";
        return switch (sector.toUpperCase(Locale.ROOT)) {
            case "GOALKEEPER" -> "Goleiro";
            case "DEFENDER" -> "Zagueiro";
            case "FULLBACK" -> "Lateral";
            case "MIDFIELDER" -> "Meio-campista";
            case "FORWARD" -> "Atacante";
            default -> "";
        };
    }

    private int estimateTokens(String text) {
        if (text == null || text.isBlank()) return 0;
        return Math.max(1, text.trim().length() / 4);
    }

    private String normalize(String text) {
        if (text == null) return "";
        return Normalizer.normalize(text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }
}
