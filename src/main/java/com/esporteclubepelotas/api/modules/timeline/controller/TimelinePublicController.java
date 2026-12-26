package com.esporteclubepelotas.api.modules.timeline.controller;

import com.esporteclubepelotas.api.modules.systemmodule.service.SystemModuleService;
import com.esporteclubepelotas.api.modules.timeline.dto.GetTimelineResponseDto;
import com.esporteclubepelotas.api.modules.timeline.dto.TimelineCategoryDto;
import com.esporteclubepelotas.api.modules.timeline.service.TimelineCategoryService;
import com.esporteclubepelotas.api.modules.timeline.service.TimelinePublicService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.List;

@RestController
@RequestMapping("/timeline")
@RequiredArgsConstructor
@Tag(name = "Linha do Tempo (Público)", description = "História oficial e marcos temporais do Esporte Clube Pelotas")
public class TimelinePublicController {

    private final TimelinePublicService timelinePublicService;
    private final TimelineCategoryService timelineCategoryService;
    private final SystemModuleService systemModuleService;

    @GetMapping
    @Operation(summary = "Obter todos os marcos da linha do tempo ordenados cronologicamente")
    public ResponseEntity<GetTimelineResponseDto> getTimeline() {
        if (!systemModuleService.isModuleActive("history")) {
            return ResponseEntity.ok(GetTimelineResponseDto.builder()
                    .data(Collections.emptyList())
                    .total(0)
                    .page(1)
                    .limit(0)
                    .totalPages(0)
                    .build());
        }
        return ResponseEntity.ok(timelinePublicService.getPublicTimeline());
    }

    @GetMapping("/categories")
    @Operation(summary = "Obter todas as categorias ativas da linha do tempo")
    public ResponseEntity<List<TimelineCategoryDto>> getCategories() {
        if (!systemModuleService.isModuleActive("history")) {
            return ResponseEntity.ok(Collections.emptyList());
        }
        return ResponseEntity.ok(timelineCategoryService.findAllPublic());
    }
}
