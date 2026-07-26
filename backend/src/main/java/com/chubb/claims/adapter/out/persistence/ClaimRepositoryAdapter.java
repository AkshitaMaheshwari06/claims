package com.chubb.claims.adapter.out.persistence;

import com.chubb.claims.application.port.ClaimRepository;
import com.chubb.claims.domain.Claim;
import com.chubb.claims.domain.ClaimId;
import com.chubb.claims.domain.ClaimStatus;
import org.springframework.stereotype.Repository;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Implements the application's {@link ClaimRepository} port on top of Spring Data JPA.
 *
 * <p>The terminal/open status lists are derived from {@link ClaimStatus#isTerminal()} rather
 * than hard-coded here, so adding a lifecycle state cannot leave this adapter silently
 * excluding it from exposure reporting.
 */
@Repository
public class ClaimRepositoryAdapter implements ClaimRepository {

    private static final List<ClaimStatus> TERMINAL = Arrays.stream(ClaimStatus.values())
            .filter(ClaimStatus::isTerminal)
            .toList();

    private static final List<ClaimStatus> OPEN_WITH_OFFICER = Arrays.stream(ClaimStatus.values())
            .filter(ClaimStatus::isOpenWithOfficer)
            .toList();

    private static final List<ClaimStatus> AWAITING_PICKUP = List.of(ClaimStatus.SUBMITTED, ClaimStatus.TRIAGED);

    private final ClaimJpaRepository jpa;

    ClaimRepositoryAdapter(ClaimJpaRepository jpa) {
        this.jpa = jpa;
    }

    /**
     * Insert or update. The existing row is loaded first so that, inside the caller's
     * transaction, we mutate the managed entity and Hibernate issues a version-checked UPDATE.
     * Building a detached entity and calling {@code save} would reset the version and defeat
     * the optimistic lock.
     */
    @Override
    public Claim save(Claim claim) {
        ClaimEntity entity = jpa.findById(claim.id().value()).orElseGet(ClaimEntity::new);
        ClaimEntityMapper.applyTo(claim, entity);
        return ClaimEntityMapper.toDomain(jpa.save(entity));
    }

    @Override
    public Optional<Claim> findById(ClaimId id) {
        return jpa.findById(id.value()).map(ClaimEntityMapper::toDomain);
    }

    @Override
    public List<Claim> findByClaimantId(String claimantId) {
        return jpa.findByClaimantIdOrderBySubmittedAtDesc(claimantId).stream()
                .map(ClaimEntityMapper::toDomain)
                .toList();
    }

    @Override
    public List<Claim> findUnassignedQueue() {
        return jpa.findUnassigned(AWAITING_PICKUP).stream()
                .map(ClaimEntityMapper::toDomain)
                .toList();
    }

    @Override
    public List<Claim> findByAssignedOfficerId(String officerId) {
        return jpa.findByAssignedOfficerIdAndStatusInOrderByLastUpdatedAtAsc(officerId, OPEN_WITH_OFFICER)
                .stream()
                .map(ClaimEntityMapper::toDomain)
                .toList();
    }

    @Override
    public List<Claim> findAllOpen() {
        return jpa.findByStatusNotIn(TERMINAL).stream()
                .map(ClaimEntityMapper::toDomain)
                .toList();
    }
}
