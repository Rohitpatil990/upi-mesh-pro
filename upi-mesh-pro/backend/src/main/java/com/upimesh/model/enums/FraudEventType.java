package com.upimesh.model.enums;

public enum FraudEventType {
    VELOCITY_VIOLATION,       // too many transactions in short window
    REPLAY_ATTEMPT,           // same ciphertext hash seen again
    TAMPERED_PACKET,          // GCM auth tag failure
    STALE_PACKET,             // signedAt older than allowed window
    FUTURE_DATED_PACKET,      // clock-skew abuse attempt
    SUSPICIOUS_AMOUNT,        // anomalous amount vs sender's history
    BLACKLISTED_DEVICE,       // packet relayed by auto-blocked node
    BURST_RELAY,              // a node is relaying abnormally many packets
    DOUBLE_SPEND_SUSPECTED,   // same sender, two different active packets
    DEVICE_AUTO_BLOCKED       // emitted when trust score drops below threshold
}
