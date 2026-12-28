package org.figuramc.fsb2.api.transfer;

import org.figuramc.fsb2.api.ProtocolSession;
import org.figuramc.fsb2.api.except.FSBStateException;
import org.figuramc.fsb2.api.utils.EventResult;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Range;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Keeps track of your transfers.
 */
public class TransferManager {
    private final ConcurrentMap<Integer, InboxCreateHandler> wantedInboxes = new ConcurrentHashMap<>();
    private final ConcurrentLinkedQueue<OutboxCreateHandler> outboxHandlers = new ConcurrentLinkedQueue<>();

    private volatile boolean allowUnanticipatedInboxes = false;

    private final AtomicInteger nextOutboundTransferId = new AtomicInteger(0);
    private final AtomicInteger nextInboundTransferId = new AtomicInteger(0);

    /**
     * map: {@code remoteID -> { theirs -> ours }}
     */
    private final ConcurrentHashMap<Integer, ConcurrentHashMap<Integer, Integer>> inboundTransferMap
            = new ConcurrentHashMap<>();

    private final ConcurrentHashMap<Integer, TransferInbox> inboundTransfers = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Integer, TransferOutbox> outboundTransfers = new ConcurrentHashMap<>();

    @FunctionalInterface
    public interface InboxCreateHandler {
        boolean tryCreate(
                int remoteID,
                int remoteTransactionID,
                int localTransactionID,
                int totalSize,
                int totalNumberOfChunks,
                long overallCRC
        );
    }

    @FunctionalInterface
    public interface OutboxCreateHandler {
        EventResult tryCreate(
                @NotNull ProtocolSession session,
                byte @NotNull [] data,
                @Range(from = 0, to = 0xFFFF) int targetSizePerChunk
        );
    }

    /**
     * The Frontend is the "active" half of the system.
     */
    public class Frontend {
        private Frontend() {
        }

        @Nullable TransferInbox tryCreateInbox(
                int remoteID,
                int remoteTransactionID,
                int localTransactionID,
                int totalSize,
                int totalNumberOfChunks,
                long overallCRC
        ) {
            InboxCreateHandler maybeHandler = wantedInboxes.remove(localTransactionID);

            if (maybeHandler == null && !allowUnanticipatedInboxes) return null;
            if (maybeHandler != null && !maybeHandler.tryCreate(
                    remoteID,
                    remoteTransactionID,
                    localTransactionID,
                    totalSize,
                    totalNumberOfChunks,
                    overallCRC
            )) return null;
            return new TransferInbox(
                    localTransactionID,
                    totalSize,
                    totalNumberOfChunks,
                    overallCRC
            );
        }

        @Nullable TransferOutbox tryCreateOutbox(
                @NotNull ProtocolSession session,
                byte @NotNull [] data,
                @Range(from = 0, to = 0xFFFF) int targetSizePerChunk
        ) {
            outer:
            for (OutboxCreateHandler handler : outboxHandlers) {
                EventResult result = handler.tryCreate(session, data, targetSizePerChunk);
                switch (result) {
                    case REJECT:
                        return null;
                    case ACCEPT:
                        break outer;
                    default:  // nothing
                }
            }
            return new TransferOutbox(session, data, targetSizePerChunk);
        }
    }

    /**
     * The Frontend is the "passive" half of the system.
     */
    public class Backend {
        private Backend() {
        }

        public void expectInbox(int id, InboxCreateHandler handler) throws FSBStateException {
            InboxCreateHandler result = wantedInboxes.putIfAbsent(id, handler);
            if (result == null) throw new FSBStateException("That local ID was already registered.");
        }

        public void handleOutbox(OutboxCreateHandler handler) throws FSBStateException {
            outboxHandlers.add(handler);
        }
    }

    public final Frontend front = new Frontend();
    public final Backend back = new Backend();
}
