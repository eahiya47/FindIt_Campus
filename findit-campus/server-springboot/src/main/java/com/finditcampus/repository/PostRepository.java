package com.finditcampus.repository;

import com.finditcampus.entity.Post;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;

public interface PostRepository extends JpaRepository<Post, Long>, JpaSpecificationExecutor<Post> {

    @Override
    @EntityGraph(attributePaths = {"user", "images", "challenge"})
    List<Post> findAll(Specification<Post> spec, Sort sort);

    @EntityGraph(attributePaths = {"user", "images", "challenge"})
    List<Post> findByUserIdOrderByCreatedAtDesc(Long userId);

    @EntityGraph(attributePaths = {"user", "images", "challenge"})
    Optional<Post> findWithDetailsById(Long id);

    @EntityGraph(attributePaths = {"user", "images", "challenge"})
    List<Post> findByTypeAndStatus(String type, String status);

    long countByStatus(String status);
}
