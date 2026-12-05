package com.kestral_bank.account_service.service;

import com.kestral_bank.account_service.dto.AccountResponse;
import com.kestral_bank.account_service.dto.AccountRevealResponse;
import com.kestral_bank.account_service.dto.BalanceCheckResponse;
import com.kestral_bank.account_service.dto.CreateAccountRequest;
import com.kestral_bank.account_service.dto.DashboardSummaryResponse;
import com.kestral_bank.account_service.dto.DepositRequest;
import com.kestral_bank.account_service.dto.LedgerEntryResponse;
import com.kestral_bank.account_service.dto.MonthlyChartPoint;
import com.kestral_bank.account_service.entity.Account;
import com.kestral_bank.account_service.entity.AccountStatus;
import com.kestral_bank.account_service.entity.EntryType;
import com.kestral_bank.account_service.entity.LedgerEntry;
import com.kestral_bank.account_service.exception.ForbiddenAccessException;
import com.kestral_bank.account_service.exception.ResourceNotFoundException;
import com.kestral_bank.account_service.repository.AccountRepository;
import com.kestral_bank.account_service.repository.LedgerEntryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Manages bank accounts, optimistic-locked balance updates, ledger entries, and CQRS dashboard reads.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AccountService {

    private static final String DEFAULT_IFSC = "KSTL0000104";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final AccountRepository accountRepository;
    private final LedgerEntryRepository ledgerEntryRepository;

    @Transactional
    public AccountResponse createAccount(UUID userId, CreateAccountRequest request) {
        BigDecimal openingDeposit = scaleMoney(request.initialDeposit());

        Account account = Account.builder()
                .userId(userId)
                .nickname(request.nickname().trim())
                .accountNumber(generateUniqueAccountNumber())
                .ifscCode(DEFAULT_IFSC)
                .accountType(request.accountType())
                .interestRate(request.accountType().getDefaultInterestRate())
                .balance(openingDeposit)
                .status(AccountStatus.ACTIVE)
                .build();

        Account saved = accountRepository.save(account);

        if (openingDeposit.compareTo(BigDecimal.ZERO) > 0) {
            recordLedger(
                    saved,
                    UUID.randomUUID(),
                    EntryType.CREDIT,
                    "NEFT",
                    openingDeposit,
                    saved.getBalance(),
                    "Opening Deposit",
                    "Opening deposit to " + saved.getNickname()
            );
        }

        log.info("Created accountId={} userId={} type={}", saved.getId(), userId, saved.getAccountType());
        return toAccountResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<AccountResponse> getUserAccounts(UUID userId) {
        return accountRepository.findByUserIdOrderByCreatedAtAsc(userId).stream()
                .map(this::toAccountResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public AccountRevealResponse revealAccount(UUID userId, UUID accountId) {
        Account account = findOwnedAccount(userId, accountId);
        return new AccountRevealResponse(
                account.getId(),
                account.getNickname(),
                account.getAccountNumber(),
                account.getIfscCode()
        );
    }

    @Transactional
    public AccountResponse deposit(UUID userId, UUID accountId, DepositRequest request) {
        Account account = findOwnedAccount(userId, accountId);
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new IllegalArgumentException("Deposits are only allowed on ACTIVE accounts");
        }

        BigDecimal depositAmount = scaleMoney(request.amount());
        account.setBalance(scaleMoney(account.getBalance().add(depositAmount)));
        Account saved = accountRepository.save(account);

        recordLedger(
                saved,
                UUID.randomUUID(),
                EntryType.CREDIT,
                "NEFT",
                depositAmount,
                saved.getBalance(),
                "Deposit",
                "Add Funds to " + saved.getNickname()
        );

        log.info("Credited accountId={} amount={} newBalance={}", saved.getId(), depositAmount, saved.getBalance());
        return toAccountResponse(saved);
    }

    @Transactional(readOnly = true)
    public Page<LedgerEntryResponse> getAccountLedger(
            UUID userId,
            UUID accountId,
            EntryType type,
            String search,
            int page,
            int size
    ) {
        findOwnedAccount(userId, accountId);
        String normalizedSearch = (search == null || search.isBlank()) ? null : search.trim();
        return ledgerEntryRepository
                .findFilteredLedger(accountId, type, normalizedSearch, PageRequest.of(page, size))
                .map(this::toLedgerResponse);
    }

    @Transactional(readOnly = true)
    public DashboardSummaryResponse getDashboardSummary(UUID userId) {
        List<Account> accounts = accountRepository.findByUserIdOrderByCreatedAtAsc(userId);
        BigDecimal netBalance = accounts.stream()
                .map(Account::getBalance)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<LedgerEntry> allEntries = ledgerEntryRepository.findByAccountUserIdOrderByCreatedAtAsc(userId);
        BigDecimal totalIncome = BigDecimal.ZERO;
        BigDecimal totalExpense = BigDecimal.ZERO;

        Map<YearMonth, BigDecimal[]> monthlyBuckets = initLastSixMonths();
        for (LedgerEntry entry : allEntries) {
            YearMonth ym = YearMonth.from(entry.getCreatedAt().atOffset(ZoneOffset.UTC));
            BigDecimal[] bucket = monthlyBuckets.get(ym);

            if (entry.getEntryType() == EntryType.CREDIT) {
                totalIncome = totalIncome.add(entry.getAmount());
                if (bucket != null) bucket[0] = bucket[0].add(entry.getAmount());
            } else {
                totalExpense = totalExpense.add(entry.getAmount());
                if (bucket != null) bucket[1] = bucket[1].add(entry.getAmount());
            }
        }

        List<MonthlyChartPoint> chartData = new ArrayList<>();
        monthlyBuckets.forEach((ym, totals) -> {
            String label = ym.getMonth().getDisplayName(TextStyle.SHORT, Locale.ENGLISH);
            chartData.add(new MonthlyChartPoint(label, scaleMoney(totals[0]), scaleMoney(totals[1])));
        });

        List<LedgerEntryResponse> recent = ledgerEntryRepository
                .findTop20ByAccountUserIdOrderByCreatedAtDesc(userId).stream()
                .map(this::toLedgerResponse)
                .toList();

        return new DashboardSummaryResponse(
                scaleMoney(netBalance),
                scaleMoney(totalIncome),
                scaleMoney(totalExpense),
                chartData,
                recent
        );
    }

    @Transactional(readOnly = true)
    public BalanceCheckResponse checkBalance(UUID accountId, BigDecimal amount) {
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found"));
        boolean sufficient = account.getStatus() == AccountStatus.ACTIVE
                && account.getBalance().compareTo(scaleMoney(amount)) >= 0;
        return new BalanceCheckResponse(account.getId(), sufficient, account.getBalance(), account.getStatus());
    }

    private Account findOwnedAccount(UUID userId, UUID accountId) {
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found"));
        if (!account.getUserId().equals(userId)) {
            throw new ForbiddenAccessException("You do not have access to this account");
        }
        return account;
    }

    private void recordLedger(
            Account account,
            UUID txnRef,
            EntryType entryType,
            String paymentMode,
            BigDecimal amount,
            BigDecimal balanceAfter,
            String category,
            String description
    ) {
        LedgerEntry entry = LedgerEntry.builder()
                .account(account)
                .transactionRef(txnRef)
                .entryType(entryType)
                .paymentMode(paymentMode)
                .status("COMPLETED")
                .amount(scaleMoney(amount))
                .balanceAfter(scaleMoney(balanceAfter))
                .category(category)
                .description(description)
                .build();
        ledgerEntryRepository.save(entry);
    }

    private Map<YearMonth, BigDecimal[]> initLastSixMonths() {
        Map<YearMonth, BigDecimal[]> map = new LinkedHashMap<>();
        YearMonth current = YearMonth.now(ZoneOffset.UTC);
        for (int i = 5; i >= 0; i--) {
            map.put(current.minusMonths(i), new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
        }
        return map;
    }

    private String generateUniqueAccountNumber() {
        String candidate;
        do {
            int suffix = 1000 + SECURE_RANDOM.nextInt(9000);
            candidate = "10492026" + suffix;
        } while (accountRepository.existsByAccountNumber(candidate));
        return candidate;
    }

    private String maskAccountNumber(String accountNumber) {
        if (accountNumber == null || accountNumber.length() < 4) {
            return "•••• •••• ••••";
        }
        return "•••• •••• " + accountNumber.substring(accountNumber.length() - 4);
    }

    private BigDecimal scaleMoney(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private AccountResponse toAccountResponse(Account account) {
        return new AccountResponse(
                account.getId(),
                account.getNickname(),
                maskAccountNumber(account.getAccountNumber()),
                account.getIfscCode(),
                account.getAccountType(),
                account.getInterestRate(),
                account.getBalance(),
                account.getStatus(),
                account.getCreatedAt()
        );
    }

    private LedgerEntryResponse toLedgerResponse(LedgerEntry entry) {
        return new LedgerEntryResponse(
                entry.getId(),
                entry.getAccount().getId(),
                entry.getTransactionRef(),
                entry.getEntryType(),
                entry.getPaymentMode(),
                entry.getStatus(),
                entry.getAmount(),
                entry.getBalanceAfter(),
                entry.getCategory(),
                entry.getDescription(),
                entry.getCreatedAt()
        );
    }
}
