package org.figuramc.fsb2.server;

import org.figuramc.fsb2.api.except.FSBStateException;
import org.figuramc.fsb2.api.transfer.TransferInbox;
import org.figuramc.fsb2.api.transfer.TransferOutbox;
import org.figuramc.fsb2.api.transfer.TransferProperties;
import org.figuramc.fsb2.api.utils.Locking;
import org.figuramc.fsb2.api.utils.Pair;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.locks.ReentrantReadWriteLock;

public class TransferRouter {
    /**
     * INBOUND: client + txid -> our inbox
     */
    private final ConcurrentMap<Pair<Integer, Integer>, TransferInbox> inbound = new ConcurrentHashMap<>();
    private final ReentrantReadWriteLock inboundLock = new ReentrantReadWriteLock();

    private int nextInboundID = 0;

    /**
     * OUTBOUND: our outbox -> client + txid
     */
    private final ConcurrentMap<Pair<Integer, Integer>, TransferOutbox> outbound = new ConcurrentHashMap<>();
    private final ReentrantReadWriteLock outboundLock = new ReentrantReadWriteLock();

    public TransferInbox newInboxFromMapping(
            int clientID, int remoteTransferID, TransferProperties properties
    ) throws FSBStateException {
        return newInboxFromMapping(
                clientID, remoteTransferID,
                properties.totalSize, properties.totalNumberOfChunks, properties.overallCRC
        );
    }

    public TransferInbox newInboxFromMapping(
            int clientID, int remoteTransferID, int totalSize, int totalNumberOfChunks, long overallCRC
    ) throws FSBStateException {
        Pair<Integer, Integer> pair = new Pair<>(clientID, remoteTransferID);
        try (Locking.Resource ignored = Locking.use(inboundLock.writeLock())) {
            if (inbound.containsKey(pair))
                throw new FSBStateException(String.format(
                        "Already existing inbox for this client/transfer pair: %s",
                        pair
                ));
            nextInboundID++;
            return inbound.computeIfAbsent(
                    pair,
                    p -> new TransferInbox(
                            nextInboundID, totalSize, totalNumberOfChunks, overallCRC
                    ).withRemote(pair)
            );
        }
    }

    public @Nullable TransferInbox getInbox(
            int clientID, int remoteTransferID
    ) {
        Pair<Integer, Integer> pair = new Pair<>(clientID, remoteTransferID);
        try (Locking.Resource ignored = Locking.use(inboundLock.readLock())) {
            return inbound.getOrDefault(pair, null);
        }
    }

    public void mapOutbox(
            TransferOutbox outbox, int clientID, int remoteTransferID
    ) throws FSBStateException {
        Pair<Integer, Integer> pair = new Pair<>(clientID, remoteTransferID);
        try (Locking.Resource ignored = Locking.use(outboundLock.writeLock())) {
            if (outbound.containsValue(outbox) || outbox.remoteID != null)
                throw new FSBStateException(String.format(
                        "Already mapped outbox to a client/transfer pair: %s",
                        outbox.remoteID
                ));
            outbox.remoteID = pair;
            outbound.put(pair, outbox);
        }
    }

    public @Nullable TransferOutbox getOutbox(int clientID, int remoteTransferID) {
        Pair<Integer, Integer> pair = new Pair<>(clientID, remoteTransferID);
        try (Locking.Resource ignored = Locking.use(outboundLock.readLock())) {
            return outbound.getOrDefault(pair, null);
        }
    }

    public void disposeInbox(TransferInbox inbox) {
        try (Locking.Resource ignored = Locking.use(inboundLock.writeLock())) {
            inbound.remove(inbox.remoteID);
        }
    }
}
