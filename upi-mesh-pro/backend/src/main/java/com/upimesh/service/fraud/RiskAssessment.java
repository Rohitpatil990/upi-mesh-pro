package com.upimesh.service.fraud;

import com.upimesh.model.enums.RiskLevel;
import lombok.*;

import java.util.ArrayList;
import java.util.List;

/**
 * Result of fraud-engine evaluation for one packet.
 * `score` is 0-100; risk level mapped from score buckets.
 */
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
@Builder
public class RiskAssessment {

    private int score;
    private RiskLevel level;
    @Builder.Default
    private List<String> reasons = new ArrayList<>();
    private boolean shouldBlock;
    private boolean shouldFlag;

    public static RiskLevel levelOf(int score) {
        if (score >= 90) return RiskLevel.CRITICAL;
        if (score >= 70) return RiskLevel.HIGH;
        if (score >= 40) return RiskLevel.MEDIUM;
        return RiskLevel.LOW;
    }
}
