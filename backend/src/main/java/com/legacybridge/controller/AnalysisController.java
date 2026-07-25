package com.legacybridge.controller;

import com.legacybridge.model.CobolAnalysis;
import com.legacybridge.parser.CobolParser;
import com.legacybridge.repository.CobolAnalysisRepository;
import com.legacybridge.service.GeminiService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/analyze")
@RequiredArgsConstructor
@CrossOrigin(origins = "http://localhost:4200", allowCredentials = "true")
public class AnalysisController {

    private final CobolAnalysisRepository repository;
    private final GeminiService geminiService;

    @GetMapping("/{id}")
    public ResponseEntity<?> getAnalysis(@PathVariable("id") UUID id) {
        return repository.findById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping
    public ResponseEntity<?> analyzeFile(@RequestParam("file") MultipartFile file) {
        try {
            if (file.isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of("error", "File is empty"));
            }

            String sourceCode = new String(file.getBytes(), StandardCharsets.UTF_8);
            String parsedStructureJson = CobolParser.parse(sourceCode);

            CobolAnalysis analysis = CobolAnalysis.builder()
                    .filename(file.getOriginalFilename())
                    .sourceCode(sourceCode)
                    .parsedStructureJson(parsedStructureJson)
                    .build();

            CobolAnalysis saved = repository.save(analysis);
            return ResponseEntity.ok(saved);
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.internalServerError().body(Map.of("error", "Failed to parse COBOL file: " + e.getMessage()));
        }
    }

    @GetMapping("/{id}/summary")
    public ResponseEntity<?> getSummary(@PathVariable("id") UUID id) {
        try {
            CobolAnalysis analysis = repository.findById(id).orElse(null);
            if (analysis == null) {
                return ResponseEntity.notFound().build();
            }

            if (analysis.getSummary() != null && !analysis.getSummary().isEmpty()) {
                return ResponseEntity.ok(Map.of("summary", analysis.getSummary()));
            }

            String summary = geminiService.generateSummary(analysis.getParsedStructureJson());
            summary = summary
            .replace("≥", ">=")
            .replace("≤", "<=")
            .replace("→", "->")
            .replace("•", "-");

    analysis.setSummary(summary);
    repository.save(analysis);

            return ResponseEntity.ok(Map.of("summary", summary));
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.internalServerError().body(Map.of("error", "Failed to generate summary: " + e.getMessage()));
        }
    }

    @GetMapping("/{id}/rules")
    public ResponseEntity<?> getRules(@PathVariable("id") UUID id) {
        try {
            CobolAnalysis analysis = repository.findById(id).orElse(null);
            if (analysis == null) {
                return ResponseEntity.notFound().build();
            }

            if (analysis.getBusinessRules() != null && !analysis.getBusinessRules().isEmpty()) {
                return ResponseEntity.ok(Map.of("rules", analysis.getBusinessRules()));
            }

            String rules = geminiService.generateBusinessRules(analysis.getSourceCode(), analysis.getParsedStructureJson());
            analysis.setBusinessRules(rules);
            repository.save(analysis);

            return ResponseEntity.ok(Map.of("rules", rules));
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.internalServerError().body(Map.of("error", "Failed to generate business rules: " + e.getMessage()));
        }
    }

    @GetMapping("/{id}/migration")
    public ResponseEntity<?> getMigration(@PathVariable("id") UUID id) {
        try {
            CobolAnalysis analysis = repository.findById(id).orElse(null);
            if (analysis == null) {
                return ResponseEntity.notFound().build();
            }

            if (analysis.getMigrationSuggestions() != null && !analysis.getMigrationSuggestions().isEmpty()) {
                return ResponseEntity.ok(Map.of("migration", analysis.getMigrationSuggestions()));
            }

            if (analysis.getBusinessRules() == null || analysis.getBusinessRules().isEmpty()) {
                String rules = geminiService.generateBusinessRules(analysis.getSourceCode(), analysis.getParsedStructureJson());
                analysis.setBusinessRules(rules);
                repository.save(analysis);
            }

            String migration = geminiService.generateMigrationSuggestions(analysis.getSourceCode(), analysis.getBusinessRules());
            analysis.setMigrationSuggestions(migration);
            repository.save(analysis);

            return ResponseEntity.ok(Map.of("migration", migration));
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.internalServerError().body(Map.of("error", "Failed to generate migration suggestions: " + e.getMessage()));
        }
    }
}
