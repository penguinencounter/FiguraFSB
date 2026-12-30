package org.figuramc.fsb2.server.uploading;

import org.figuramc.fsb2.api.PlayerSession;
import org.figuramc.fsb2.api.except.EventResultException;
import org.figuramc.fsb2.api.except.FSBInvalidDataException;
import org.figuramc.fsb2.api.except.FSBStateException;
import org.figuramc.fsb2.api.packets.Packet;
import org.figuramc.fsb2.api.packets.s2c.S2CUploadResponsePacket;
import org.figuramc.fsb2.api.transfer.TransferInbox;
import org.figuramc.fsb2.api.transfer.TransferInboxCallbacks;
import org.figuramc.fsb2.api.utils.Scheduler;
import org.figuramc.fsb2.server.*;
import org.figuramc.fsb2.server.internals.NetworkingService;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static java.util.concurrent.CompletableFuture.completedFuture;

/**
 * Keeps track of ongoing uploads, among other things.
 */
public class UploadManager {
    private static @Nullable UUID getConnectionForInbox(ServerSession session, TransferInbox inbox) {
        PlayerSession remote = session.getRemoteById(inbox.remoteID.a);
        if (remote != null) {
            return remote.info.uuid;
        }
        return null;
    }

    @SuppressWarnings("UnusedReturnValue")
    private static boolean sendResponse(ServerSession session, TransferInbox inbox, Packet<?> packet) {
        UUID uuid = getConnectionForInbox(session, inbox);
        if (uuid == null) return false;
        Object server = session.bindRef.get();
        if (server == null) return false;
        NetworkingService.SERVICE.sendToPlayer(server, uuid, packet);
        return true;
    }

    public static void setup(TransferInbox inbox, ServerSession session) {
        FSBServerEvents eventBus = session.eventBus;
        TransferRouter transfers = session.transfers;
        // TODO: Configurable timeout?
        Scheduler.Watchdog watchdog = new Scheduler.Watchdog(
                () -> inbox.maybeReject("timed out"), 5.0
        );
        session.scheduler.enqueue(watchdog);
        inbox.callbacks = new UploadEventHandler(watchdog, transfers, session, eventBus);
    }

    private static class UploadEventHandler implements TransferInboxCallbacks {
        private final Scheduler.Watchdog watchdog;
        private final TransferRouter transfers;
        private final ServerSession session;
        private final FSBServerEvents eventBus;

        public UploadEventHandler(Scheduler.Watchdog watchdog,
                                  TransferRouter transfers,
                                  ServerSession session,
                                  FSBServerEvents eventBus) {
            this.watchdog = watchdog;
            this.transfers = transfers;
            this.session = session;
            this.eventBus = eventBus;
        }

        @Override
        public void onChunk(TransferInbox it, int chunkID) {
            watchdog.kick(5.0);
        }

        private void finish(TransferInbox it) {
            transfers.disposeInbox(it);
        }

        private void complete(TransferInbox it) {
            sendResponse(
                    session, it, new S2CUploadResponsePacket(
                            it.getNetworkedID(),
                            S2CUploadResponsePacket.Status.COMPLETE,
                            "Avatar uploaded!"
                    )
            );
            finish(it);
        }

        private void reject(TransferInbox it, String reason) {
            sendResponse(
                    session, it, new S2CUploadResponsePacket(
                            it.getNetworkedID(),
                            S2CUploadResponsePacket.Status.REJECT,
                            reason
                    )
            );
            finish(it);
        }

        private void exception(TransferInbox it, Throwable e) {
            reject(it, ServerUtil.formatError(e));
            FSB.LOGGER.warn("Error in upload", e);
        }

        @Override
        public void onComplete(TransferInbox it) {
            watchdog.cancel();
            eventBus.uploadCheck.dispatch(new FSBServerEvents.UploadResultEvent(it), session)
                    .thenCompose(result -> onComplete_2(result, it))
                    .whenComplete((ok, ex) -> {
                        if (ex != null) exception(it, ex);
                    });
        }

        private CompletableFuture<Void> onComplete_2(Boolean result, TransferInbox it) {
            if (result == null) throw EventResultException.noResult("uploadCheck", Boolean.class, null, null);
            if (!result) {
                reject(it, "Upload rejected by server post-processing");
                return completedFuture(null);
            }

            byte[] content;
            try {
                content = it.joinToByteArray();
            } catch (FSBInvalidDataException e) {
                reject(it, "Checksum mismatch");
                return completedFuture(null);
            } catch (FSBStateException e) {
                throw new RuntimeException(e);
            }

            // TODO: Actually handle the upload? lol
            FSB.LOGGER.info(String.format("Got an upload: %d bytes! yay!", content.length));
            complete(it);
            return completedFuture(null);
        }

        @Override
        public void onReject(TransferInbox it, String reason) {
            watchdog.cancel();
            reject(it, "Transfer failed: " + reason);
        }
    }
}
