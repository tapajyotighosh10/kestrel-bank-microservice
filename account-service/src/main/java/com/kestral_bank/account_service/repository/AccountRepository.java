package com.kestral_bank.account_service.repository;

import com.kestral_bank.account_service.entity.Account;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AccountRepository extends JpaRepository<Account, UUID> {

    List<Account> findByUserIdOrderByCreatedAtAsc(UUID userId);

    boolean existsByAccountNumber(String accountNumber);
}
