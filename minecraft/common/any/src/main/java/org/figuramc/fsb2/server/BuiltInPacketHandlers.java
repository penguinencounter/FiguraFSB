package org.figuramc.fsb2.server;

import org.figuramc.fsb2.api.PlayerSession;
import org.figuramc.fsb2.api.except.EventResultException;
import org.figuramc.fsb2.api.except.FSBArgumentException;
import org.figuramc.fsb2.api.except.FSBException;
import org.figuramc.fsb2.api.except.FSBStateException;
import org.figuramc.fsb2.api.packets.c2s.C2SBeginUploadPacket;
import org.figuramc.fsb2.api.packets.s2c.S2CUploadResponsePacket;
import org.figuramc.fsb2.api.packets.transfer.*;
import org.figuramc.fsb2.api.transfer.TransferInbox;
import org.figuramc.fsb2.api.transfer.TransferOutbox;
import org.figuramc.fsb2.server.uploading.UploadManager;

import static org.figuramc.fsb2.server.FSBServerEvents.wrap;
import static org.figuramc.fsb2.server.internals.NetworkingService.SERVICE;

public class BuiltInPacketHandlers {
    private final ServerSession session;

    BuiltInPacketHandlers(ServerSession session) {
        this.session = session;
    }

    private void failToHandle(String description, Throwable e) {
        session.logger.warn("Failed to handle " + description, e);
    }

    void setup() {
        try {
            // S2R
            session.onReceive(TransferChunkPacket.REC, this::handleTransferChunkPacket);
            session.onReceive(TransferAbortPacket.REC, this::handleTransferAbortPacket);
            session.onReceive(TransferBeginPacket.REC, this::handleTransferBeginPacket);

            // R2S
            session.onReceive(TransferAckPacket.REC, this::handleTransferAckPacket);
            session.onReceive(TransferCompletePacket.REC, this::handleTransferCompletePacket);

            // Uploading
            session.onReceive(C2SBeginUploadPacket.REC, this::handleBeginUploadPacket);
        } catch (FSBStateException e) {
            throw new RuntimeException(e);
        }
    }

    private FSBServerEvents events() {
        return session.eventBus;
    }

    private void handleTransferChunkPacket(TransferChunkPacket p, Object c) {
        try {
            PlayerSession remote = session.getRemote(c);
            TransferInbox inbox = session.transfers.getInbox(remote.sessionID, p.networkedID);
            if (inbox == null) throw new NullPointerException("No inbox for this session + transaction");
            if (!p.validate()) {
                // :skull:
                String reason = String.format("chunk #%d failed per-chunk crc", p.chunkID);
                if (inbox.maybeReject(reason))
                    SERVICE.sendUnchecked(
                            c,
                            new TransferCompletePacket(p.networkedID, false, reason)
                    );
                return;
            }
            boolean complete = inbox.receive(p.chunkID, p.data, false);
            if (complete) {
                SERVICE.sendUnchecked(
                        c,
                        new TransferCompletePacket(p.networkedID, true, "you're winner!")
                );
            }
        } catch (FSBException | RuntimeException e) {
            failToHandle("transfer chunk", e);
        }
    }

    private void handleTransferAbortPacket(TransferAbortPacket p, Object c) {
        try {
            PlayerSession remote = session.getRemote(c);
            TransferInbox inbox = session.transfers.getInbox(remote.sessionID, p.networkedID);
            if (inbox == null) throw new NullPointerException("No inbox for this session + transaction");
            if (inbox.getState() == TransferInbox.State.OPEN)
                inbox.maybeReject("Client closed the transfer early");

        } catch (FSBException | RuntimeException e) {
            failToHandle("transfer close", e);
        }
    }

    private void handleTransferBeginPacket(TransferBeginPacket p, Object c) {
        TransferInbox inbox = null;
        goAway:
        {
            try {
                PlayerSession remote = session.getRemote(c);
                inbox = session.transfers.getInbox(remote.sessionID, p.networkedID);
                if (inbox == null) {
                    session.logger.warn(
                            "Failed transfer open attempt (remote {}, {}), nothing to write chunks into",
                            remote, p.networkedID
                    );
                    break goAway;
                }
                Boolean allowed = events().transferBegin.dispatch(
                        new FSBServerEvents.TransferBegin(p, remote, inbox),
                        session
                );
                if (allowed == null) {
                    inbox.maybeReject("Event handler threw exception");
                    throw EventResultException.noResult("transferBegin", Boolean.class, null, null);
                }
                if (!allowed) {
                    FSB.LOGGER.info(
                            "Transfer begin rejected by event handler: {} into {} ({})",
                            remote.blame(),
                            p.networkedID,
                            inbox
                    );
                    inbox.maybeReject("transferBegin event handler rejected open request");
                    break goAway;
                }

                FSB.LOGGER.info(
                        "Transfer (receive) begins: {} -> {} ({})",
                        remote.blame(),
                        p.networkedID,
                        inbox
                );
                // OK!
                SERVICE.sendUnchecked(c, new TransferAckPacket(p.networkedID));
                return;
            } catch (FSBArgumentException e) {
                session.logger.warn(
                        "Failed transfer open attempt (remote {}, {}), missing remote registration",
                        c, p.networkedID
                );
                // Fall through to reject
            } catch (RuntimeException e) {
                failToHandle("transfer begin", e);
                if (inbox != null) inbox.maybeReject("exception on open: " + e.getMessage());
                // Fall through to reject
            }
        }
        // If we don't have something valid, just echo the same ID back in a rejection.
        if (inbox != null) SERVICE.sendUnchecked(
                c,
                new TransferCompletePacket(p.networkedID, false, "Rejected: " + inbox.getReason())
        );
        else SERVICE.sendUnchecked(
                c,
                new TransferCompletePacket(p.networkedID, false, "Something went wrong. (See server log for details)")
        );
    }

    private void handleTransferAckPacket(TransferAckPacket p, Object c) {
        PlayerSession remote;
        try {
            remote = session.getRemote(c);
            TransferOutbox outbox = session.transfers.getOutbox(remote.sessionID, p.networkedID);
            if (outbox == null) throw new NullPointerException("No outbox for this transaction");
            outbox.accepted();
        } catch (FSBStateException | FSBArgumentException e) {
            failToHandle("transfer accept", e);
        }
    }

    private void handleBeginUploadPacket(C2SBeginUploadPacket p, Object c) {
        PlayerSession remote;
        try {
            remote = session.getRemote(c);
            events().uploadBefore.dispatch(wrap(p, remote), session)
                    .whenComplete((ok, ex) -> {
                        if (ex != null) {
                            failToHandle("begin upload request", ex);
                            SERVICE.sendUnchecked(
                                    c,
                                    new S2CUploadResponsePacket(
                                            p.transferId,
                                            S2CUploadResponsePacket.Status.REJECT,
                                            ServerUtil.formatError(ex)
                                    )
                            );
                        } else handleBeginUploadPacket_2(ok, p, c, remote);
                    });

        } catch (RuntimeException | FSBArgumentException e) {
            SERVICE.sendUnchecked(
                    c, new S2CUploadResponsePacket(p.transferId, S2CUploadResponsePacket.Status.REJECT, ServerUtil.formatError(e))
            );
            failToHandle("begin upload request (dispatch)", e);
        }
    }

    // what if suspend functions were real
    private void handleBeginUploadPacket_2(Boolean result, C2SBeginUploadPacket p, Object c, PlayerSession remote) {
        try {
            if (result == null) throw EventResultException.noResult("uploadBefore", Boolean.class, null, null);
            if (!result) {
                FSB.LOGGER.info(
                        "upload cancelled by event handler: {} upload into slot '{}' (remote tx {})",
                        remote.blame(),
                        p.avatarSlot,
                        p.transferId
                );

                SERVICE.sendUnchecked(
                        c, new S2CUploadResponsePacket(
                                p.transferId,
                                S2CUploadResponsePacket.Status.REJECT,
                                "Blocked by upload handler"
                        )
                );
                return;
            }
            TransferInbox inbox = session.transfers.newInboxFromMapping(remote.sessionID, p.transferId, p.properties);
            UploadManager.setup(inbox, session);

            SERVICE.sendUnchecked(
                    c,
                    new S2CUploadResponsePacket(p.transferId, S2CUploadResponsePacket.Status.CONTINUE, "ok")
            );
        } catch (FSBStateException | RuntimeException e) {
            SERVICE.sendUnchecked(
                    c, new S2CUploadResponsePacket(p.transferId, S2CUploadResponsePacket.Status.REJECT, ServerUtil.formatError(e))
            );
            failToHandle("begin upload request (stage 2)", e);
        }
    }

    private void handleTransferCompletePacket(TransferCompletePacket packet, Object c) {
        // TODO
    }
}
