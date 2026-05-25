package com.platform.agenthub.service.billing;

import com.platform.agenthub.exception.InsufficientBalanceException;
import com.platform.agenthub.model.billing.Account;
import com.platform.agenthub.model.billing.BillingTransaction;
import com.platform.agenthub.store.AccountStore;
import com.platform.agenthub.store.BillingTransactionStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class AccountService {

    private static final Logger log = LoggerFactory.getLogger(AccountService.class);

    private final AccountStore accountStore;
    private final BillingTransactionStore transactionStore;

    public AccountService(AccountStore accountStore, BillingTransactionStore transactionStore) {
        this.accountStore = accountStore;
        this.transactionStore = transactionStore;
    }

    public Account createAccount(String userName, String role, String merchantName) {
        Account account = new Account();
        account.setAccountId(UUID.randomUUID().toString());
        account.setUserName(userName);
        account.setRole(role);
        account.setMerchantName(merchantName);
        account.setBalance(0);
        account.setCreditLimit(0);
        account.setStatus("ACTIVE");
        String now = Instant.now().toString();
        account.setCreatedAt(now);
        account.setUpdatedAt(now);
        accountStore.add(account);
        return account;
    }

    public Account findByAccountId(String accountId) {
        return accountStore.findByAccountId(accountId);
    }

    public Account findByUserName(String userName) {
        return accountStore.findByUserName(userName);
    }

    public List<Account> getAllAccounts() {
        return accountStore.getAll();
    }

    public List<Account> getMerchants() {
        return accountStore.findByRole("MERCHANT");
    }

    public boolean hasSufficientBalance(String accountId, long requiredAmount) {
        Account account = accountStore.findByAccountId(accountId);
        return account != null && account.getBalance() >= requiredAmount;
    }

    public Account recharge(String accountId, long amountInFen) {
        if (amountInFen <= 0) {
            throw new IllegalArgumentException("充值金额必须大于0");
        }
        Account account = accountStore.findByAccountId(accountId);
        if (account == null) {
            throw new IllegalArgumentException("账户不存在: " + accountId);
        }

        long newBalance = account.getBalance() + amountInFen;
        account.setBalance(newBalance);
        account.setUpdatedAt(Instant.now().toString());
        accountStore.update(accountId, account);

        BillingTransaction tx = new BillingTransaction();
        tx.setTransactionId(UUID.randomUUID().toString());
        tx.setAccountId(accountId);
        tx.setType("RECHARGE");
        tx.setAmount(amountInFen);
        tx.setBalanceAfter(newBalance);
        tx.setDescription("充值 " + String.format("%.2f", amountInFen / 100.0) + " 元");
        tx.setCreatedAt(Instant.now().toString());
        transactionStore.add(tx);

        log.info("账户充值: accountId={}, amount={} fen, newBalance={}", accountId, amountInFen, newBalance);
        return account;
    }

    public Account debit(String accountId, long amountInFen, String counterpartyAccountId,
                         String planId, String taskId, String agentId, String description) {
        Account account = accountStore.findByAccountId(accountId);
        if (account == null) {
            throw new IllegalArgumentException("账户不存在: " + accountId);
        }
        if (account.getBalance() < amountInFen) {
            throw new InsufficientBalanceException(account.getBalance(), amountInFen);
        }

        long newBalance = account.getBalance() - amountInFen;
        account.setBalance(newBalance);
        account.setUpdatedAt(Instant.now().toString());
        accountStore.update(accountId, account);

        BillingTransaction tx = new BillingTransaction();
        tx.setTransactionId(UUID.randomUUID().toString());
        tx.setAccountId(accountId);
        tx.setCounterpartyAccountId(counterpartyAccountId);
        tx.setType("CHARGE");
        tx.setAmount(-amountInFen);
        tx.setBalanceAfter(newBalance);
        tx.setPlanId(planId);
        tx.setTaskId(taskId);
        tx.setAgentId(agentId);
        tx.setDescription(description);
        tx.setCreatedAt(Instant.now().toString());
        transactionStore.add(tx);

        log.info("账户扣费: accountId={}, amount={} fen, newBalance={}, planId={}, taskId={}",
                accountId, amountInFen, newBalance, planId, taskId);
        return account;
    }

    public Account credit(String accountId, long amountInFen, String counterpartyAccountId,
                          String type, String description) {
        Account account = accountStore.findByAccountId(accountId);
        if (account == null) {
            throw new IllegalArgumentException("账户不存在: " + accountId);
        }

        long newBalance = account.getBalance() + amountInFen;
        account.setBalance(newBalance);
        account.setUpdatedAt(Instant.now().toString());
        accountStore.update(accountId, account);

        BillingTransaction tx = new BillingTransaction();
        tx.setTransactionId(UUID.randomUUID().toString());
        tx.setAccountId(accountId);
        tx.setCounterpartyAccountId(counterpartyAccountId);
        tx.setType(type);
        tx.setAmount(amountInFen);
        tx.setBalanceAfter(newBalance);
        tx.setDescription(description);
        tx.setCreatedAt(Instant.now().toString());
        transactionStore.add(tx);

        log.info("账户入账: accountId={}, amount={} fen, type={}, newBalance={}",
                accountId, amountInFen, type, newBalance);
        return account;
    }
}
