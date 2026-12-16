package com.finditcampus.repository;

import com.finditcampus.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update User u set u.trustScore = u.trustScore + :delta where u.id = :id")
    int adjustTrustScore(@Param("id") Long id, @Param("delta") int delta);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update User u set u.trustScore = 0 where u.id = :id and u.trustScore < 0")
    int clampTrustScoreToZero(@Param("id") Long id);
}
