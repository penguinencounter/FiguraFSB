package org.figuramc.fsb2.api.transfer;

public interface TransferInboxCallbacks {
    /**
     * useful for e.g. kicking a watchdog timer ("keep alive")
     */
    void onChunk(TransferInbox it, int chunkID);

    void onComplete(TransferInbox it);

    void onReject(TransferInbox it, String reason);
}
