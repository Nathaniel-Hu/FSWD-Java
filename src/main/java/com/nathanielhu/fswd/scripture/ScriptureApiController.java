package com.nathanielhu.fswd.scripture;

import java.net.URI;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * REST API for scriptures. Reading is open to everyone; adding, editing and deleting
 * require the admin login (see {@code SecurityConfig}).
 *
 * <ul>
 *   <li>{@code GET  /api/scriptures/random[?excludeId=5]} - a random scripture, or 404 if there are none</li>
 *   <li>{@code GET  /api/scriptures} - all scriptures</li>
 *   <li>{@code GET  /api/scriptures/{id}} - one scripture, or 404</li>
 *   <li>{@code POST /api/scriptures} - add one; returns 201 with its URL in the Location header</li>
 *   <li>{@code PUT  /api/scriptures/{id}} - replace one with new values; returns 200, or 404</li>
 *   <li>{@code DELETE /api/scriptures/{id}} - delete one; returns 204 (no content), or 404</li>
 * </ul>
 * Invalid input to POST or PUT returns 400 with the field errors (see ScriptureApiErrors).
 */
@RestController
@RequestMapping("/api/scriptures")
public class ScriptureApiController {

    private final ScriptureService service;

    public ScriptureApiController(ScriptureService service) {
        this.service = service;
    }

    @GetMapping("/random")
    public ResponseEntity<ScriptureResponse> random(@RequestParam(required = false) Long excludeId) {
        return ResponseEntity.of(service.random(excludeId).map(ScriptureResponse::from));
    }

    @GetMapping
    public List<ScriptureResponse> all() {
        return service.findAll().stream().map(ScriptureResponse::from).toList();
    }

    @GetMapping("/{id}")
    public ResponseEntity<ScriptureResponse> one(@PathVariable long id) {
        return ResponseEntity.of(service.findById(id).map(ScriptureResponse::from));
    }

    @PostMapping
    public ResponseEntity<ScriptureResponse> add(@Validated @RequestBody ScriptureRequest request) {
        Scripture saved = service.add(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(saved.getId())
                .toUri();
        return ResponseEntity.created(location).body(ScriptureResponse.from(saved));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ScriptureResponse> update(@PathVariable long id,
            @Validated @RequestBody ScriptureRequest request) {
        return ResponseEntity.of(service.update(id, request).map(ScriptureResponse::from));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id) {
        return service.delete(id)
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }
}
