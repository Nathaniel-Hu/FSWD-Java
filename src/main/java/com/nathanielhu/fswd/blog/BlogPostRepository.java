package com.nathanielhu.fswd.blog;

import org.springframework.data.jpa.repository.JpaRepository;

/** Database access for blog posts. Spring Data writes the implementation. */
public interface BlogPostRepository extends JpaRepository<BlogPost, Long> {
}
