package com.finditcampus.repository;

import com.finditcampus.entity.Claim;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ClaimRepository extends JpaRepository<Claim, Long> {

    @EntityGraph(attributePaths = {"attempts", "conversation"})
    Optional<Claim> findWithDetailsByPostIdAndClaimantId(Long postId, Long claimantId);

    @EntityGraph(attributePaths = {"claimant", "attempts", "conversation"})
    List<Claim> findWithDetailsByPostIdOrderByCreatedAtAsc(Long postId);

    @EntityGraph(attributePaths = {"post", "post.user", "claimant", "attempts", "conversation"})
    Optional<Claim> findWithDetailsById(Long id);

    @EntityGraph(attributePaths = {"post", "conversation"})
    List<Claim> findByClaimantIdOrderByCreatedAtDesc(Long claimantId);

    @EntityGraph(attributePaths = {"post", "claimant", "conversation"})
    List<Claim> findByPostUserIdOrderByCreatedAtDesc(Long userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Claim c set c.status = 'CONFIRMED' where c.id = :id and c.status <> 'CONFIRMED'")
    int confirmIfNotConfirmed(@Param("id") Long id);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Claim c set c.status = 'REJECTED' where c.post.id = :postId and c.id <> :claimId and c.status = 'PENDING'")
    int rejectOtherPendingClaims(@Param("postId") Long postId, @Param("claimId") Long claimId);
}
