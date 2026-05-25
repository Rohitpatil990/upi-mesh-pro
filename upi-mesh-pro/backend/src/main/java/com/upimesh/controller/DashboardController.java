package com.upimesh.controller;

import com.upimesh.dto.AnalyticsDto;
import com.upimesh.model.entity.Account;
import com.upimesh.model.entity.Device;
import com.upimesh.model.entity.FraudEvent;
import com.upimesh.model.entity.RetryQueueItem;
import com.upimesh.model.entity.Transaction;
import com.upimesh.repository.*;
import com.upimesh.service.AnalyticsService;
import com.upimesh.service.recovery.RetryEngine;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/dashboard")
@Tag(name = "Dashboard", description = "Read-only views consumed by the React dashboard")
public class DashboardController {

    private final AccountRepository accounts;
    private final TransactionRepository txs;
    private final FraudEventRepository frauds;
    private final RetryQueueRepository retryQ;
    private final DeviceRepository devices;
    private final AnalyticsService analyticsService;
    private final RetryEngine retryEngine;

    public DashboardController(AccountRepository accounts,
                               TransactionRepository txs,
                               FraudEventRepository frauds,
                               RetryQueueRepository retryQ,
                               DeviceRepository devices,
                               AnalyticsService analyticsService,
                               RetryEngine retryEngine) {
        this.accounts = accounts;
        this.txs = txs;
        this.frauds = frauds;
        this.retryQ = retryQ;
        this.devices = devices;
        this.analyticsService = analyticsService;
        this.retryEngine = retryEngine;
    }

    @Operation(summary = "All payment accounts and balances")
    @GetMapping("/accounts")
    public ResponseEntity<List<Account>> accounts() {
        return ResponseEntity.ok(accounts.findAll());
    }

    @Operation(summary = "Recent transactions (latest 50)")
    @GetMapping("/transactions")
    public ResponseEntity<List<Transaction>> transactions() {
        return ResponseEntity.ok(txs.findTop50ByOrderBySettledAtDesc());
    }

    @Operation(summary = "All registered mesh devices")
    @GetMapping("/devices")
    public ResponseEntity<List<Device>> devices() {
        return ResponseEntity.ok(devices.findAll());
    }

    @Operation(summary = "Recent fraud events (latest 50)")
    @GetMapping("/fraud")
    public ResponseEntity<List<FraudEvent>> fraud() {
        return ResponseEntity.ok(frauds.findTop50ByOrderByCreatedAtDesc());
    }

    @Operation(summary = "Retry queue snapshot")
    @GetMapping("/retry")
    public ResponseEntity<List<RetryQueueItem>> retry() {
        return ResponseEntity.ok(retryQ.findTop20ByOrderByCreatedAtDesc());
    }

    @Operation(summary = "Retry-engine analytics")
    @GetMapping("/retry/stats")
    public ResponseEntity<Map<String, Object>> retryStats() {
        return ResponseEntity.ok(retryEngine.analytics());
    }

    @Operation(summary = "Aggregated dashboard analytics")
    @GetMapping("/analytics")
    public ResponseEntity<AnalyticsDto> analytics() {
        return ResponseEntity.ok(analyticsService.snapshot());
    }
}
