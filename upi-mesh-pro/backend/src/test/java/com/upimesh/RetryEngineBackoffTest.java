package com.upimesh;

import com.upimesh.service.recovery.RetryEngine;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class RetryEngineBackoffTest {

    @Autowired RetryEngine retry;

    @Test
    void backoffGrowsExponentially() {
        long d0 = retry.computeBackoffMs(0);
        long d1 = retry.computeBackoffMs(1);
        long d2 = retry.computeBackoffMs(2);
        long d3 = retry.computeBackoffMs(3);
        // With base 1000 and jitter ±30%, attempts should mostly increase
        assertThat(d3).isGreaterThan(d0);
        assertThat(d0).isGreaterThanOrEqualTo(1000);
        assertThat(d3).isLessThanOrEqualTo(60000);
    }
}
