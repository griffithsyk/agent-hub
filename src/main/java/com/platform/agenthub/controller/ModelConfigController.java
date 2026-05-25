package com.platform.agenthub.controller;

import com.platform.agenthub.model.agent.ModelConfig;
import com.platform.agenthub.store.ModelConfigStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/api/model-configs")
public class ModelConfigController {

    private static final Logger log = LoggerFactory.getLogger(ModelConfigController.class);

    private final ModelConfigStore store;

    public ModelConfigController(ModelConfigStore store) {
        this.store = store;
    }

    @GetMapping
    public ResponseEntity<List<ModelConfig>> listAll() {
        return ResponseEntity.ok(store.getAll());
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> getById(@PathVariable String id) {
        ModelConfig config = store.findById(id);
        if (config == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Collections.singletonMap("error", "Model config not found: " + id));
        }
        return ResponseEntity.ok(config);
    }

    @PostMapping
    public ResponseEntity<?> create(@RequestBody Map<String, Object> body) {
        String name = (String) body.getOrDefault("name", "");
        String apiUrl = (String) body.getOrDefault("api_url", "");
        String modelName = (String) body.getOrDefault("model_name", "");

        if (name.isEmpty() || apiUrl.isEmpty() || modelName.isEmpty()) {
            return badRequest("name, api_url, model_name are required");
        }

        ModelConfig config = new ModelConfig();
        config.setId(UUID.randomUUID().toString());
        config.setName(name);
        config.setProvider((String) body.getOrDefault("provider", "other"));
        config.setApiUrl(apiUrl);
        config.setApiKey((String) body.getOrDefault("api_key", ""));
        config.setModelName(modelName);
        config.setTemperature(clampTemperature(body.get("temperature")));
        config.setCreatedAt(Instant.now().toString());
        config.setUpdatedAt(Instant.now().toString());

        if (Boolean.TRUE.equals(body.get("is_default"))) {
            store.add(config);
            store.setDefault(config.getId());
        } else {
            store.add(config);
        }
        log.info("Model config created: id={}, name={}", config.getId(), config.getName());
        return ResponseEntity.status(HttpStatus.CREATED).body(config);
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> update(@PathVariable String id, @RequestBody Map<String, Object> body) {
        ModelConfig existing = store.findById(id);
        if (existing == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Collections.singletonMap("error", "Model config not found: " + id));
        }

        if (body.containsKey("name")) existing.setName((String) body.get("name"));
        if (body.containsKey("provider")) existing.setProvider((String) body.get("provider"));
        if (body.containsKey("api_url")) existing.setApiUrl((String) body.get("api_url"));
        if (body.containsKey("api_key")) existing.setApiKey((String) body.get("api_key"));
        if (body.containsKey("model_name")) existing.setModelName((String) body.get("model_name"));
        if (body.containsKey("temperature")) existing.setTemperature(clampTemperature(body.get("temperature")));
        existing.setUpdatedAt(Instant.now().toString());

        if (Boolean.TRUE.equals(body.get("is_default"))) {
            store.setDefault(id);
        }

        ModelConfig updated = store.update(id, existing);
        log.info("Model config updated: id={}", id);
        return ResponseEntity.ok(updated);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> delete(@PathVariable String id) {
        ModelConfig removed = store.remove(id);
        if (removed == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Collections.singletonMap("error", "Model config not found: " + id));
        }
        log.info("Model config deleted: id={}", id);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/set-default")
    public ResponseEntity<?> setDefault(@PathVariable String id) {
        ModelConfig config = store.findById(id);
        if (config == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Collections.singletonMap("error", "Model config not found: " + id));
        }
        store.setDefault(id);
        log.info("Model config set as default: id={}, name={}", id, config.getName());
        return ResponseEntity.ok(store.findById(id));
    }

    private double clampTemperature(Object value) {
        if (value instanceof Number) {
            return Math.max(0.0, Math.min(2.0, ((Number) value).doubleValue()));
        }
        return 0.3;
    }

    private ResponseEntity<Map<String, String>> badRequest(String message) {
        Map<String, String> error = new LinkedHashMap<>();
        error.put("error", message);
        return ResponseEntity.badRequest().body(error);
    }
}
