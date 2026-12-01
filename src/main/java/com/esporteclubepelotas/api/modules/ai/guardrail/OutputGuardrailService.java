package com.esporteclubepelotas.api.modules.ai.guardrail;

import com.esporteclubepelotas.api.common.security.HtmlSanitizerHelper;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Builder;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class OutputGuardrailService {

    private static final int MAX_ANSWER_LENGTH = 1800;
    private static final BigDecimal MIN_GROUNDEDNESS_THRESHOLD = new BigDecimal("0.60");
    private static final Pattern NUMBER_TOKEN_PATTERN = Pattern.compile("\\b\\d+\\b");

    private final ObjectMapper objectMapper;

    @Value
    @Builder
    public static class OutputValidation {
        String safeAnswer;
        BigDecimal groundednessScore;
        boolean fallbackApplied;
    }

    public OutputValidation validateAndGround(
            String rawAnswer,
            String toolName,
            Map<String, Object> toolResult
    ) {
        if (rawAnswer == null || rawAnswer.isBlank()) {
            return OutputValidation.builder()
                    .safeAnswer(buildSafeFallback(toolName, toolResult))
                    .groundednessScore(BigDecimal.ONE)
                    .fallbackApplied(true)
                    .build();
        }

        String sanitized = HtmlSanitizerHelper.sanitizePlainText(rawAnswer).trim();
        if (sanitized.length() > MAX_ANSWER_LENGTH) {
            sanitized = sanitized.substring(0, MAX_ANSWER_LENGTH) + "...";
        }

        if (toolResult == null || toolResult.isEmpty()) {
            return OutputValidation.builder()
                    .safeAnswer(sanitized)
                    .groundednessScore(BigDecimal.ONE)
                    .fallbackApplied(false)
                    .build();
        }

        BigDecimal score = computeGroundednessScore(sanitized, toolResult);
        if (score.compareTo(MIN_GROUNDEDNESS_THRESHOLD) < 0) {
            return OutputValidation.builder()
                    .safeAnswer(buildSafeFallback(toolName, toolResult))
                    .groundednessScore(score)
                    .fallbackApplied(true)
                    .build();
        }

        return OutputValidation.builder()
                .safeAnswer(sanitized)
                .groundednessScore(score)
                .fallbackApplied(false)
                .build();
    }

    public String buildSafeFallback(String toolName, Map<String, Object> toolResult) {
        if (toolResult != null && !toolResult.isEmpty()) {
            if ("buscarProximoJogo".equals(toolName) && Boolean.TRUE.equals(toolResult.get("found"))) {
                return String.format(
                        "Informações oficiais do próximo jogo: Pelotas x %s em %s (%s - %s).",
                        toolResult.getOrDefault("opponentName", "Adversário"),
                        toolResult.getOrDefault("matchDateBrt", "data a definir"),
                        toolResult.getOrDefault("stadiumName", "Boca do Lobo"),
                        toolResult.getOrDefault("championshipName", "Campeonato")
                );
            }
            if ("buscarUltimosLancesPartida".equals(toolName) && Boolean.TRUE.equals(toolResult.get("found"))) {
                return String.format(
                        "Resumo oficial da partida: Pelotas %s x %s %s (%s).",
                        toolResult.getOrDefault("pelotasScore", 0),
                        toolResult.getOrDefault("opponentScore", 0),
                        toolResult.getOrDefault("opponentName", "Adversário"),
                        toolResult.getOrDefault("status", "")
                );
            }
            if ("buscarElencoAtual".equals(toolName) && Boolean.TRUE.equals(toolResult.get("found"))) {
                return String.format(
                        "Elenco %s (%s) com %s atleta(s) ativo(s).",
                        toolResult.getOrDefault("squadName", "Oficial"),
                        toolResult.getOrDefault("year", ""),
                        toolResult.getOrDefault("athleteCount", 0)
                );
            }
            if ("gerarRascunhoResumoJogo".equals(toolName) && toolResult.containsKey("actionId")) {
                return String.format(
                        "Rascunho criado com status %s (ID %s). Confirme no painel administrativo para salvar como matéria.",
                        toolResult.getOrDefault("status", "AGUARDANDO_APROVACAO"),
                        toolResult.get("actionId")
                );
            }
            if ("buscarInfoEstadio".equals(toolName) && Boolean.TRUE.equals(toolResult.get("found"))) {
                return String.format(
                        "%s fica em %s (capacidade: %s).",
                        toolResult.getOrDefault("title", "Estádio Boca do Lobo"),
                        toolResult.getOrDefault("address", "Pelotas/RS"),
                        toolResult.getOrDefault("capacity", "não informada")
                );
            }
            if ("buscarPlanosSocio".equals(toolName) && Boolean.TRUE.equals(toolResult.get("found"))) {
                return String.format(
                        "O Esporte Clube Pelotas possui %s plano(s) de sócio ativo(s) disponíveis no portal.",
                        toolResult.getOrDefault("count", 0)
                );
            }
            if ("buscarUltimasNoticias".equals(toolName) && Boolean.TRUE.equals(toolResult.get("found"))) {
                return String.format(
                        "Foram encontradas %s notícia(s) recente(s) no portal oficial do Pelotas.",
                        toolResult.getOrDefault("count", 0)
                );
            }
            if ("buscarIdentidadeClube".equals(toolName) && Boolean.TRUE.equals(toolResult.get("found"))) {
                return String.format(
                        "%s (%s), fundado em %s. Cores oficiais: %s.",
                        toolResult.getOrDefault("clubName", "Esporte Clube Pelotas"),
                        toolResult.getOrDefault("nickname", "Lobão / Áureo-Cerúleo"),
                        toolResult.getOrDefault("foundedAt", "11 de outubro de 1908"),
                        toolResult.getOrDefault("officialColors", "Azul Cerúleo e Amarelo Ouro")
                );
            }
        }
        return "O Assistente do Lobão está temporariamente em modo de contingência. "
                + "Consulte o calendário oficial de jogos e notícias diretamente no portal.";
    }

    private BigDecimal computeGroundednessScore(String answer, Map<String, Object> toolResult) {
        String contextSerialized;
        try {
            contextSerialized = objectMapper.writeValueAsString(toolResult);
        } catch (Exception ex) {
            contextSerialized = String.valueOf(toolResult);
        }

        Set<String> answerNumbers = extractNumbers(answer);
        if (answerNumbers.isEmpty()) {
            return new BigDecimal("0.90");
        }

        Set<String> contextNumbers = extractNumbers(contextSerialized);
        int matched = 0;
        for (String token : answerNumbers) {
            if (contextNumbers.contains(token)) {
                matched++;
            }
        }
        return BigDecimal.valueOf(matched)
                .divide(BigDecimal.valueOf(answerNumbers.size()), 2, RoundingMode.HALF_UP);
    }

    private Set<String> extractNumbers(String text) {
        Set<String> numbers = new HashSet<>();
        Matcher matcher = NUMBER_TOKEN_PATTERN.matcher(text);
        while (matcher.find()) {
            numbers.add(matcher.group());
        }
        return numbers;
    }
}
