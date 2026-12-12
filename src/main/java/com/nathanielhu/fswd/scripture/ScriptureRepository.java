package com.nathanielhu.fswd.scripture;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Database access for scriptures. Spring Data writes the implementation:
 * {@link JpaRepository} provides save, findById, findAll, count and more, and the
 * methods below are turned into queries from their names.
 */
public interface ScriptureRepository extends JpaRepository<Scripture, Long> {

    // SELECT COUNT(*) FROM scripture WHERE id <> ?
    long countByIdNot(Long id);

    // SELECT * FROM scripture WHERE id <> ? (one page of results)
    Page<Scripture> findByIdNot(Long id, Pageable pageable);
}
