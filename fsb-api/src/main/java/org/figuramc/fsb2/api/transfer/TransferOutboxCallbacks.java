package org.figuramc.fsb2.api.transfer;

public interface TransferOutboxCallbacks {
    void onAcknowledge(TransferOutbox it);

    void onProgress(TransferOutbox it, int sent, int total);

    void onComplete(TransferOutbox it);

    void onReject(TransferOutbox it, String reason);
}
