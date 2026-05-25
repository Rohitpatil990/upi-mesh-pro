package com.upimesh.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.*;

import java.math.BigDecimal;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor
@Schema(description = "Demo helper — simulate a sender phone creating an encrypted packet")
public class SendPaymentRequest {

    @NotBlank
    private String senderVpa;

    @NotBlank
    private String receiverVpa;

    @NotNull @DecimalMin("0.01") @DecimalMax("1000000.00")
    private BigDecimal amount;

    @NotBlank
    private String pin;

    @Size(max = 100)
    private String note;

    @Min(1) @Max(20)
    private int ttl = 6;

    @NotBlank
    private String senderDeviceId;
}
