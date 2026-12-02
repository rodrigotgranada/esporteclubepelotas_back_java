package com.esporteclubepelotas.api.modules.news.controller;

import com.esporteclubepelotas.api.modules.news.dto.*;
import com.esporteclubepelotas.api.modules.news.service.NewsPublicService;
import com.esporteclubepelotas.api.modules.systemmodule.service.SystemModuleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Collections;
import java.util.List;

@RestController
@RequestMapping("/news")
@RequiredArgsConstructor
@Tag(name = "News (Público)", description = "Endpoints públicos de leitura de matérias")
public class NewsPublicController {

    private final NewsPublicService newsPublicService;
    private final SystemModuleService systemModuleService;

    @GetMapping
    @Operation(summary = "Listar matérias públicas com paginação e filtros")
    public ResponseEntity<GetNewsResponseDto> findAll(@ModelAttribute QueryNewsDto query) {
        return ResponseEntity.ok(newsPublicService.findAll(query));
    }

    @GetMapping("/featured")
    @Operation(summary = "Obter matérias em destaque para carrossel ou capa")
    public ResponseEntity<List<NewsArticleDto>> findFeatured(@RequestParam(defaultValue = "4") int limit) {
        if (!systemModuleService.isModuleActive("news")) {
            return ResponseEntity.ok(Collections.emptyList());
        }
        boolean femaleActive = systemModuleService.isModuleActive("female");
        boolean youthActive = systemModuleService.isModuleActive("youth");
        List<NewsArticleDto> filtered = newsPublicService.findFeatured(limit).stream()
                .filter(a -> (femaleActive || !a.isFemale()) && (youthActive || !a.isYouth()))
                .toList();
        return ResponseEntity.ok(filtered);
    }

    @GetMapping("/categories")
    @Operation(summary = "Listar categorias públicas ativas")
    public ResponseEntity<List<NewsCategoryDto>> findAllCategories() {
        if (!systemModuleService.isModuleActive("news")) {
            return ResponseEntity.ok(Collections.emptyList());
        }
        return ResponseEntity.ok(newsPublicService.findAllCategories());
    }

    @GetMapping("/{slug}/prev-next")
    @Operation(summary = "Obter matéria anterior e próxima cronológica")
    public ResponseEntity<PrevNextNewsResponseDto> getPrevNext(@PathVariable String slug) {
        return ResponseEntity.ok(newsPublicService.getPrevNext(slug));
    }

    @GetMapping("/{slug}")
    @Operation(summary = "Obter detalhes de uma matéria pública por slug")
    public ResponseEntity<NewsArticleDto> findBySlug(@PathVariable String slug) {
        return ResponseEntity.ok(newsPublicService.findBySlug(slug));
    }
}
