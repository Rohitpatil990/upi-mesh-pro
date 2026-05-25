package com.upimesh.service;

import com.upimesh.dto.AnalyticsDto;
import com.upimesh.model.enums.PacketStatus;
import com.upimesh.repository.FraudEventRepository;
import com.upimesh.repository.RetryQueueRepository;
import com.upimesh.repository.TransactionRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@Service
public class AnalyticsService {

    private final TransactionRepository txRepo;
    private final FraudEventRepository fraudRepo;
    private final RetryQueueRepository retryRepo;

    public AnalyticsService(TransactionRepository txRepo,
                            FraudEventRepository fraudRepo,
                            RetryQueueRepository retryRepo) {
        this.txRepo = txRepo;
        this.fraudRepo = fraudRepo;
        this.retryRepo = retryRepo;
    }

    public AnalyticsDto snapshot() {
        Map<String, Long> statusBreakdown = new HashMap<>();
        for (Object[] row : txRepo.statusBreakdown()) {
            statusBreakdown.put(((PacketStatus) row[0]).name(), (Long) row[1]);
        }
        Map<String, Long> fraudByType = new HashMap<>();
        for (Object[] row : fraudRepo.countByTypeSince(Instant.now().minusSeconds(3600))) {
            fraudByType.put(row[0].toString(), (Long) row[1]);
        }
        BigDecimal totalVolume = BigDecimal.ZERO;
        var settled = txRepo.findTop50ByOrderBySettledAtDesc();
        double latencySum = 0;
        int latencyCnt = 0;
        for (var t : settled) {
            if (t.getStatus() == PacketStatus.SETTLED) {
                totalVolume = totalVolume.add(t.getAmount());
            }
        }
        return AnalyticsDto.builder()
                .totalSettled(txRepo.countByStatus(PacketStatus.SETTLED))
                .totalDuplicates(txRepo.countByStatus(PacketStatus.DUPLICATE))
                .totalInvalid(txRepo.countByStatus(PacketStatus.INVALID))
                .totalRejected(txRepo.countByStatus(PacketStatus.REJECTED))
                .retryQueueDepth(retryRepo.countByStatus(PacketStatus.RETRYING))
                .fraudEventsLastHour(fraudByType.values().stream().mapToLong(Long::longValue).sum())
                .totalVolumeSettled(totalVolume)
                .statusBreakdown(statusBreakdown)
                .fraudByType(fraudByType)
                .avgLatencyMs(0)
                .build();
    }
}
