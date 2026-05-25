package com.platform.agenthub.controller;

import com.platform.agenthub.model.agent.CapabilityDefinition;
import com.platform.agenthub.store.CapabilityDefinitionStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/api/capability-catalog")
public class CapabilityCatalogController {

    private static final Logger log = LoggerFactory.getLogger(CapabilityCatalogController.class);

    private final CapabilityDefinitionStore store;

    public CapabilityCatalogController(CapabilityDefinitionStore store) {
        this.store = store;
    }

    @GetMapping
    public ResponseEntity<List<CapabilityDefinition>> listAll() {
        return ResponseEntity.ok(store.getAll());
    }

    @GetMapping("/published")
    public ResponseEntity<List<CapabilityDefinition>> listPublished() {
        return ResponseEntity.ok(store.findPublished());
    }

    @PostMapping
    public ResponseEntity<?> create(@RequestBody Map<String, Object> body) {
        String code = (String) body.getOrDefault("code", "");
        String name = (String) body.getOrDefault("name", "");
        if (code.isEmpty() || name.isEmpty()) {
            return badRequest("code 和 name 不能为空");
        }
        if (store.findByCode(code) != null) {
            return badRequest("能力编码已存在: " + code);
        }

        CapabilityDefinition def = new CapabilityDefinition();
        def.setCode(code);
        def.setName(name);
        def.setDescription((String) body.getOrDefault("description", ""));
        def.setInputSchema((String) body.getOrDefault("input_schema", ""));
        def.setOutputSchema((String) body.getOrDefault("output_schema", ""));
        def.setPublished(Boolean.TRUE.equals(body.get("published")));
        def.setCreatedAt(Instant.now().toString());
        def.setUpdatedAt(Instant.now().toString());

        store.add(def);
        log.info("Capability definition created: code={}", code);
        return ResponseEntity.status(HttpStatus.CREATED).body(def);
    }

    @PutMapping("/{code}")
    public ResponseEntity<?> update(@PathVariable String code, @RequestBody Map<String, Object> body) {
        CapabilityDefinition existing = store.findByCode(code);
        if (existing == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Collections.singletonMap("error", "能力定义不存在: " + code));
        }

        if (body.containsKey("name")) existing.setName((String) body.get("name"));
        if (body.containsKey("description")) existing.setDescription((String) body.get("description"));
        if (body.containsKey("input_schema")) existing.setInputSchema((String) body.get("input_schema"));
        if (body.containsKey("output_schema")) existing.setOutputSchema((String) body.get("output_schema"));
        existing.setUpdatedAt(Instant.now().toString());

        CapabilityDefinition updated = store.update(code, existing);
        return ResponseEntity.ok(updated);
    }

    @DeleteMapping("/{code}")
    public ResponseEntity<?> delete(@PathVariable String code) {
        CapabilityDefinition removed = store.remove(code);
        if (removed == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Collections.singletonMap("error", "能力定义不存在: " + code));
        }
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{code}/publish")
    public ResponseEntity<?> togglePublish(@PathVariable String code, @RequestBody Map<String, Object> body) {
        CapabilityDefinition existing = store.findByCode(code);
        if (existing == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Collections.singletonMap("error", "能力定义不存在: " + code));
        }

        boolean published = Boolean.TRUE.equals(body.get("published"));
        existing.setPublished(published);
        existing.setUpdatedAt(Instant.now().toString());

        CapabilityDefinition updated = store.update(code, existing);
        log.info("Capability {} {}", code, published ? "published" : "unpublished");
        return ResponseEntity.ok(updated);
    }

    private ResponseEntity<Map<String, String>> badRequest(String message) {
        Map<String, String> error = new LinkedHashMap<>();
        error.put("error", message);
        return ResponseEntity.badRequest().body(error);
    }
}
