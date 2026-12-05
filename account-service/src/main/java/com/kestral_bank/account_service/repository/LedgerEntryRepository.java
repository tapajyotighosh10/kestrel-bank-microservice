package com.kestral_bank.account_service.repository;

import com.kestral_bank.account_service.entity.EntryType;
import com.kestral_bank.account_service.entity.LedgerEntry;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, UUID> {

    @Query("""
            SELECT l FROM LedgerEntry l
            WHERE l.account.id = :accountId
              AND (:entryType IS NULL OR l.entryType = :entryType)
              AND (:search IS NULL OR LOWER(l.description) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(l.paymentMode) LIKE LOWER(CONCAT('%', :search, '%')))
            ORDER BY l.createdAt DESC
            """)
    Page<LedgerEntry> findFilteredLedger(
            @Param("accountId") UUID accountId,
            @Param("entryType") EntryType entryType,
            @Param("search") String search,
            Pageable pageable
    );

    List<LedgerEntry> findTop20ByAccountUserIdOrderByCreatedAtDesc(UUID userId);

    List<LedgerEntry> findByAccountUserIdOrderByCreatedAtAsc(UUID userId);
}
