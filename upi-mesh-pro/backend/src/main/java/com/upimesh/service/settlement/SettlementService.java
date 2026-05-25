package com.upimesh.service.settlement;

import com.upimesh.exception.DomainExceptions.InsufficientFundsException;
import com.upimesh.exception.DomainExceptions.UnknownAccountException;
import com.upimesh.model.PaymentInstruction;
import com.upimesh.model.entity.Account;
import com.upimesh.model.entity.Transaction;
import com.upimesh.model.enums.PacketStatus;
import com.upimesh.model.enums.RiskLevel;
import com.upimesh.repository.AccountRepository;
import com.upimesh.repository.TransactionRepository;
import com.upimesh.service.fraud.RiskAssessment;
import com.upimesh.service.websocket.MeshEventBroadcaster;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

/**
 * The ledger update layer.
 *
 *   @Transactional(REPEATABLE_READ) — ensures the balance read isn't
 *   invalidated mid-flight by a concurrent debit on the same account.
 *
 *   PESSIMISTIC_WRITE on Account row — SELECT ... FOR UPDATE blocks other
 *   writers on the same row, so the debit/credit pair is serialized per
 *   account-pair without locking the whole table.
 *
 *   Optimistic @Version on Account is the defense-in-depth fallback.
 *
 *   Unique index on transactions.packet_hash is the bedrock — even if every
 *   other layer is bypassed, the DB rejects a second insert.
 */
@Service
public class SettlementService {

    private static final Logger log = LoggerFactory.getLogger(SettlementService.class);

    private final AccountRepository accounts;
    private final TransactionRepository transactions;
    private final MeshEventBroadcaster broadcaster;

    public SettlementService(AccountRepository accounts,
                             TransactionRepository transactions,
                             MeshEventBroadcaster broadcaster) {
        this.accounts = accounts;
        this.transactions = transactions;
        this.broadcaster = broadcaster;
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ, rollbackFor = Exception.class)
    public Transaction settle(PaymentInstruction instruction,
                              String packetHash,
                              String bridgeNodeId,
                              int hopCount,
                              RiskAssessment risk) {

        // ---- Pessimistic-lock both accounts in deterministic order to avoid deadlock ----
        String first  = instruction.getSenderVpa().compareTo(instruction.getReceiverVpa()) < 0
                ? instruction.getSenderVpa() : instruction.getReceiverVpa();
        String second = first.equals(instruction.getSenderVpa())
                ? instruction.getReceiverVpa() : instruction.getSenderVpa();

        accounts.findByVpaForUpdate(first)
                .orElseThrow(() -> new UnknownAccountException("Unknown VPA: " + first));
        accounts.findByVpaForUpdate(second)
                .orElseThrow(() -> new UnknownAccountException("Unknown VPA: " + second));

        Account sender = accounts.findById(instruction.getSenderVpa())
                .orElseThrow(() -> new UnknownAccountException("Unknown sender: " + instruction.getSenderVpa()));
        Account receiver = accounts.findById(instruction.getReceiverVpa())
                .orElseThrow(() -> new UnknownAccountException("Unknown receiver: " + instruction.getReceiverVpa()));

        BigDecimal amount = instruction.getAmount();
        if (amount.signum() <= 0) throw new IllegalArgumentException("Amount must be positive");
        if (!sender.isActive() || !receiver.isActive())
            throw new UnknownAccountException("Account inactive");

        // ---- Insufficient funds → ledger row with REJECTED status ----
        if (sender.getBalance().compareTo(amount) < 0) {
            log.warn("[Settle] INSUFFICIENT: {} has ₹{}, tried ₹{}",
                    sender.getVpa(), sender.getBalance(), amount);
            Transaction rej = persistTx(instruction, packetHash, bridgeNodeId, hopCount,
                    PacketStatus.REJECTED, risk, "insufficient_funds");
            throw new InsufficientFundsException("Insufficient funds for " + sender.getVpa());
        }

        sender.setBalance(sender.getBalance().subtract(amount));
        receiver.setBalance(receiver.getBalance().add(amount));
        accounts.save(sender);
        accounts.save(receiver);

        Transaction tx = persistTx(instruction, packetHash, bridgeNodeId, hopCount,
                PacketStatus.SETTLED, risk, null);

        log.info("[Settle] OK tx#{} {} -> {} ₹{} via bridge {} hops={} risk={}",
                tx.getId(), tx.getSenderVpa(), tx.getReceiverVpa(),
                amount, bridgeNodeId, hopCount, risk == null ? "n/a" : risk.getLevel());

        broadcaster.broadcast("SETTLED", Map.of(
                "transactionId", tx.getId(),
                "sender", tx.getSenderVpa(),
                "receiver", tx.getReceiverVpa(),
                "amount", amount.toPlainString(),
                "bridge", bridgeNodeId,
                "hops", hopCount,
                "risk", risk == null ? "LOW" : risk.getLevel().name()
        ));

        return tx;
    }

    private Transaction persistTx(PaymentInstruction instr, String hash,
                                  String bridge, int hops,
                                  PacketStatus status,
                                  RiskAssessment risk,
                                  String rejectionReason) {
        Transaction tx = Transaction.builder()
                .packetHash(hash)
                .nonce(instr.getNonce())
                .senderVpa(instr.getSenderVpa())
                .receiverVpa(instr.getReceiverVpa())
                .amount(instr.getAmount())
                .signedAt(Instant.ofEpochMilli(instr.getSignedAt()))
                .settledAt(Instant.now())
                .bridgeNodeId(bridge)
                .hopCount(hops)
                .status(status)
                .riskScore(risk == null ? 0 : risk.getScore())
                .riskLevel(risk == null ? RiskLevel.LOW : risk.getLevel())
                .rejectionReason(rejectionReason)
                .build();
        return transactions.save(tx);
    }
}
