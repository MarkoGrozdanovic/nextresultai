package com.nextresultai.match.adapter.persistence;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

interface MatchJpaRepository extends JpaRepository<MatchEntity, String> {

    /** Locks the row, so two transactions cannot update the same match at once. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<MatchEntity> findWithLockById(String id);
}
