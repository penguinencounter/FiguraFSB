package org.figuramc.fsb2.server;

import org.figuramc.fsb2.api.except.FSBStateException;
import org.figuramc.fsb2.api.transfer.TransferInbox;
import org.figuramc.fsb2.api.transfer.TransferOutbox;
import org.figuramc.fsb2.api.utils.Pair;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

public class TransferRouter {
    /**
     * INBOUND: client + txid -> our inbox
     */
    private final ConcurrentMap<Pair<Integer, Integer>, TransferInbox> inbound = new ConcurrentHashMap<>();

    private int nextInboundID = 0;

    /**
     * OUTBOUND: our outbox -> client + txid
     */
    private final ConcurrentMap<TransferOutbox, Pair<Integer, Integer>> outbound = new ConcurrentHashMap<>();

    public TransferInbox newInboxFromMapping(
            int clientID, int remoteTransferID, int totalSize, int totalNumberOfChunks, long overallCRC
    ) throws FSBStateException {
        synchronized (inbound) {
            Pair<Integer, Integer> pair = new Pair<>(clientID, remoteTransferID);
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
                    )
            );
        }
    }

    public void mapOutbox(
            TransferOutbox outbox, int clientID, int remoteTransferID
    ) throws FSBStateException {
        synchronized (outbound) {
            Pair<Integer, Integer> pair = new Pair<>(clientID, remoteTransferID);
            if (outbound.containsKey(outbox) || outbox.remoteID != null)
                throw new FSBStateException(String.format(
                        "Already mapped outbox to a client/transfer pair: %s",
                        outbox.remoteID
                ));
            outbox.remoteID = pair;
            outbound.put(outbox, pair);
        }
    }
}
