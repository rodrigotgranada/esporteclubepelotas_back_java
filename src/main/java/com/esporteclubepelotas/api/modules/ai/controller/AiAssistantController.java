package com.esporteclubepelotas.api.modules.ai.controller;

import com.esporteclubepelotas.api.common.exception.BusinessException;
import com.esporteclubepelotas.api.modules.ai.dto.AiChatRequestDto;
import com.esporteclubepelotas.api.modules.ai.dto.AiChatResponseDto;
import com.esporteclubepelotas.api.modules.ai.service.AgentOrchestratorService;
import com.esporteclubepelotas.api.modules.setting.service.SettingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/ai/assistant")
@RequiredArgsConstructor
@Tag(name = "AI Assistant (Lobão)", description = "Assistente oficial do Lobão com Guardrails e Tool Calling determinístico")
public class AiAssistantController {

    private final AgentOrchestratorService orchestratorService;
    private final SettingService settingService;

    @PostMapping("/chat")
    @Operation(summary = "Conversa com o Assistente do Lobão sobre jogos, lances, elenco, estádio, sócios e notícias")
    public ResponseEntity<AiChatResponseDto> chat(@RequestBody AiChatRequestDto request) {
        if (!settingService.isAiAssistantEnabled()) {
            throw new BusinessException(
                    "O Assistente do Lobão está temporariamente desativado pela administração.",
                    HttpStatus.SERVICE_UNAVAILABLE
            );
        }
        String prompt = request != null ? request.getPrompt() : null;
        return ResponseEntity.ok(orchestratorService.handleFanChat(prompt));
    }
}
