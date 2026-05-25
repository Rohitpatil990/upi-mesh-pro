package com.upimesh.model.enums;

/**
 * Role a device plays in the mesh.
 *
 * SENDER  — originated a payment instruction
 * RELAY   — pure forwarder; never has internet
 * BRIDGE  — has occasional internet; uploads to backend
 * RECEIVER — destination of a payment
 *
 * A single physical phone may play multiple roles simultaneously.
 */
public enum DeviceRole {
    SENDER,
    RELAY,
    BRIDGE,
    RECEIVER
}
