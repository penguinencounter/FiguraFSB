package org.figuramc.fsb2.api.transfer;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

public interface TransferInboxCallbacks {
    /**
     * useful for e.g. kicking a watchdog timer ("keep alive")
     */
    void onChunk(TransferInbox it, int chunkID);

    void onComplete(TransferInbox it);

    void onReject(TransferInbox it, String reason);

    static TransferInboxCallbacks create(
            BiConsumer<TransferInbox, Integer> onChunk,
            Consumer<TransferInbox> onComplete,
            BiConsumer<TransferInbox, String> onReject
    ) {
        return new TransferInboxCallbacks() {
            @Override
            public void onChunk(TransferInbox it, int chunkID) {
                onChunk.accept(it, chunkID);
            }

            @Override
            public void onComplete(TransferInbox it) {
                onComplete.accept(it);
            }

            @Override
            public void onReject(TransferInbox it, String reason) {
                onReject.accept(it, reason);
            }
        };
    }
}
