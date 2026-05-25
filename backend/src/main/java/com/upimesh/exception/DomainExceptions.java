package com.upimesh.exception;

/**
 * Custom exception hierarchy. All extend RuntimeException so JPA transactional
 * boundaries can rollback automatically.
 */
public class DomainExceptions {

    public static class UpiMeshException extends RuntimeException {
        public UpiMeshException(String msg) { super(msg); }
        public UpiMeshException(String msg, Throwable t) { super(msg, t); }
    }

    public static class TamperedPacketException extends UpiMeshException {
        public TamperedPacketException(String msg, Throwable t) { super(msg, t); }
    }

    public static class StalePacketException extends UpiMeshException {
        public StalePacketException(String msg) { super(msg); }
    }

    public static class FutureDatedPacketException extends UpiMeshException {
        public FutureDatedPacketException(String msg) { super(msg); }
    }

    public static class DuplicatePacketException extends UpiMeshException {
        public DuplicatePacketException(String msg) { super(msg); }
    }

    public static class InsufficientFundsException extends UpiMeshException {
        public InsufficientFundsException(String msg) { super(msg); }
    }

    public static class BlockedDeviceException extends UpiMeshException {
        public BlockedDeviceException(String msg) { super(msg); }
    }

    public static class UnknownAccountException extends UpiMeshException {
        public UnknownAccountException(String msg) { super(msg); }
    }

    public static class RouteNotFoundException extends UpiMeshException {
        public RouteNotFoundException(String msg) { super(msg); }
    }

    public static class HighRiskTransactionException extends UpiMeshException {
        public HighRiskTransactionException(String msg) { super(msg); }
    }
}
