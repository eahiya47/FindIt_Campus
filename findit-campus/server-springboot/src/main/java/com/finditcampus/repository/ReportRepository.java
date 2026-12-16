package com.finditcampus.repository;

import com.finditcampus.entity.Report;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ReportRepository extends JpaRepository<Report, Long> {

    boolean existsByReporterIdAndTargetTypeAndTargetIdAndStatus(
        Long reporterId, String targetType, Long targetId, String status
    );

    @EntityGraph(attributePaths = {"reporter"})
    List<Report> findAllByOrderByCreatedAtDesc();

    long countByStatus(String status);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Report r set r.status = :status where r.id = :id and r.status = 'OPEN'")
    int transitionFromOpen(@Param("id") Long id, @Param("status") String status);
}
