package com.nathanielhu.fswd.blog;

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
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * REST API for blog posts. Reading is open to everyone; creating, editing and deleting
 * require the admin login (see {@code SecurityConfig}).
 *
 * <ul>
 *   <li>{@code GET  /api/posts} - all posts, newest first</li>
 *   <li>{@code GET  /api/posts/{id}} - one post, or 404</li>
 *   <li>{@code POST /api/posts} - create one; returns 201 with its URL in the Location header</li>
 *   <li>{@code PUT  /api/posts/{id}} - replace one with new values; returns 200, or 404</li>
 *   <li>{@code DELETE /api/posts/{id}} - delete one; returns 204 (no content), or 404</li>
 * </ul>
 * Invalid input to POST or PUT returns 400 with the field errors (see ApiErrors).
 */
@RestController
@RequestMapping("/api/posts")
public class BlogPostApiController {

    private final BlogPostService service;

    public BlogPostApiController(BlogPostService service) {
        this.service = service;
    }

    @GetMapping
    public List<BlogPostResponse> all() {
        return service.findAll().stream().map(BlogPostResponse::from).toList();
    }

    @GetMapping("/{id}")
    public ResponseEntity<BlogPostResponse> one(@PathVariable long id) {
        return ResponseEntity.of(service.findById(id).map(BlogPostResponse::from));
    }

    @PostMapping
    public ResponseEntity<BlogPostResponse> add(@Validated @RequestBody BlogPostRequest request) {
        BlogPost saved = service.add(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(saved.getId())
                .toUri();
        return ResponseEntity.created(location).body(BlogPostResponse.from(saved));
    }

    @PutMapping("/{id}")
    public ResponseEntity<BlogPostResponse> update(@PathVariable long id,
            @Validated @RequestBody BlogPostRequest request) {
        return ResponseEntity.of(service.update(id, request).map(BlogPostResponse::from));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id) {
        return service.delete(id)
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }
}
