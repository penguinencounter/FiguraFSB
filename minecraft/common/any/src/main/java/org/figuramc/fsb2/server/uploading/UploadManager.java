package org.figuramc.fsb2.server.uploading;

import org.figuramc.fsb2.api.transfer.TransferInbox;
import org.figuramc.fsb2.api.transfer.TransferInboxCallbacks;
import org.figuramc.fsb2.server.FSBServerEvents;

/**
 * Keeps track of ongoing uploads, among other things.
 */
public class UploadManager {

    public void bind(TransferInbox inbox, FSBServerEvents eventBus) {
        inbox.callbacks = new TransferInboxCallbacks() {
            @Override
            public void onChunk(TransferInbox it, int chunkID) {

            }

            private void finish(TransferInbox it) {

            }

            @Override
            public void onComplete(TransferInbox it) {
//                eventBus.uploadCheck
                finish(it);
            }

            @Override
            public void onReject(TransferInbox it, String reason) {
                finish(it);
            }
        };
    }
}
