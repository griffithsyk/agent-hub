package com.platform.agenthub.controller;

import com.platform.agenthub.model.agent.PromptConfig;
import com.platform.agenthub.store.PromptConfigStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/api/prompt-configs")
public class PromptConfigController {

    private static final Logger log = LoggerFactory.getLogger(PromptConfigController.class);

    private final PromptConfigStore store;

    public PromptConfigController(PromptConfigStore store) {
        this.store = store;
    }

    @GetMapping
    public ResponseEntity<List<PromptConfig>> listAll() {
        return ResponseEntity.ok(store.getAll());
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> getById(@PathVariable String id) {
        PromptConfig config = store.findById(id);
        if (config == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Collections.singletonMap("error", "Prompt config not found: " + id));
        }
        return ResponseEntity.ok(config);
    }

    @PostMapping
    public ResponseEntity<?> create(@RequestBody Map<String, Object> body) {
        String name = (String) body.getOrDefault("name", "");
        String systemPrompt = (String) body.getOrDefault("system_prompt", "");

        if (name.isEmpty() || systemPrompt.isEmpty()) {
            Map<String, String> error = new LinkedHashMap<>();
            error.put("error", "name and system_prompt are required");
            return ResponseEntity.badRequest().body(error);
        }

        PromptConfig config = new PromptConfig();
        config.setId(UUID.randomUUID().toString());
        config.setName(name);
        config.setDescription((String) body.getOrDefault("description", ""));
        config.setSystemPrompt(systemPrompt);
        config.setDefault(Boolean.TRUE.equals(body.get("is_default")));
        config.setCreatedAt(Instant.now().toString());
        config.setUpdatedAt(Instant.now().toString());

        store.add(config);
        log.info("Prompt config created: id={}, name={}", config.getId(), config.getName());
        return ResponseEntity.status(HttpStatus.CREATED).body(config);
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> update(@PathVariable String id, @RequestBody Map<String, Object> body) {
        PromptConfig existing = store.findById(id);
        if (existing == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Collections.singletonMap("error", "Prompt config not found: " + id));
        }

        if (body.containsKey("name")) existing.setName((String) body.get("name"));
        if (body.containsKey("description")) existing.setDescription((String) body.get("description"));
        if (body.containsKey("system_prompt")) existing.setSystemPrompt((String) body.get("system_prompt"));
        if (body.containsKey("is_default")) existing.setDefault(Boolean.TRUE.equals(body.get("is_default")));
        existing.setUpdatedAt(Instant.now().toString());

        PromptConfig updated = store.update(id, existing);
        log.info("Prompt config updated: id={}", id);
        return ResponseEntity.ok(updated);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> delete(@PathVariable String id) {
        PromptConfig removed = store.remove(id);
        if (removed == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Collections.singletonMap("error", "Prompt config not found: " + id));
        }
        log.info("Prompt config deleted: id={}", id);
        return ResponseEntity.noContent().build();
    }
}
