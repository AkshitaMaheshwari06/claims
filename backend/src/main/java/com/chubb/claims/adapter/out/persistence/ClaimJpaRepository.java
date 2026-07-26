package com.chubb.claims.adapter.out.persistence;

import com.chubb.claims.domain.ClaimStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

/** Spring Data repository. Query methods are named after the screen they serve. */
interface ClaimJpaRepository extends JpaRepository<ClaimEntity, UUID> {

    List<ClaimEntity> findByClaimantIdOrderBySubmittedAtDesc(String claimantId);

    List<ClaimEntity> findByAssignedOfficerIdAndStatusInOrderByLastUpdatedAtAsc(
            String assignedOfficerId, List<ClaimStatus> statuses);

    /**
     * The shared intake queue: triaged, nobody owns it. Oldest first so the team drains the
     * backlog rather than cherry-picking the newest arrivals.
     */
    @Query("""
            select c from ClaimEntity c
            where c.assignedOfficerId is null
              and c.status in :statuses
            order by c.submittedAt asc
            """)
    List<ClaimEntity> findUnassigned(@Param("statuses") List<ClaimStatus> statuses);

    /** Every claim still carrying exposure. Backs the manager dashboard. */
    List<ClaimEntity> findByStatusNotIn(List<ClaimStatus> terminalStatuses);
}
