package com.nathanielhu.fswd.comment;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Database access for comments. {@code @EntityGraph} loads the authors in the same query,
 * instead of one more query per author.
 */
public interface CommentRepository extends JpaRepository<Comment, Long> {

    @EntityGraph(attributePaths = "author")
    List<Comment> findAllByOrderByCreatedAtAscIdAsc();

    @EntityGraph(attributePaths = "author")
    List<Comment> findByPostIdOrderByCreatedAtAscIdAsc(Long postId);

    @EntityGraph(attributePaths = "author")
    Optional<Comment> findByIdAndPostId(Long id, Long postId);
}
