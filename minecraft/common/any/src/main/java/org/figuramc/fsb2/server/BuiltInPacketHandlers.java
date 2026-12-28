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
import org.figuramc.fsb2.api.utils.EventResult;
import org.figuramc.fsb2.server.internals.NetworkingService;

import static org.figuramc.fsb2.server.FSBServerEvents.wrap;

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
            // TODO: Tell client something bad happened if one of these failed and we have enough info for that
            session.onReceive(TransferChunkPacket.REC, this::handleTransferChunkPacket);
            session.onReceive(TransferClosePacketS2R.REC, this::handleTransferClosePacketS2R);
            session.onReceive(TransferStandbyPacket.REC, this::handleTransferStandbyPacket);
            session.onReceive(TransferOpenPacket.REC, this::handleTransferOpenPacket);

            // R2S
            session.onReceive(TransferAcceptPacket.REC, this::handleTransferAcceptPacket);

            // Uploading
            session.onReceive(C2SBeginUploadPacket.REC, this::handleBeginUploadPacket);
        } catch (FSBStateException e) {
            throw new RuntimeException(e);
        }
    }

    private void handleTransferChunkPacket(TransferChunkPacket p, Object c) {
        try {
            PlayerSession remote = session.getRemote(c);
            TransferInbox inbox = session.transfers.getInbox(remote.sessionID, p.transactionID);
            if (inbox == null) throw new NullPointerException("No inbox for this session + transaction");
            inbox.receive(p.chunkID, p.data, false);
        } catch (FSBException | RuntimeException e) {
            failToHandle("transfer chunk", e);
        }
    }

    private void handleTransferClosePacketS2R(TransferClosePacketS2R p, Object c) {
        try {
            PlayerSession remote = session.getRemote(c);
            TransferInbox inbox = session.transfers.getInbox(remote.sessionID, p.transactionID);
            if (inbox == null) throw new NullPointerException("No inbox for this session + transaction");
            if (inbox.getState() == TransferInbox.State.OPEN)
                inbox.maybeReject("Client closed the transfer early");

        } catch (FSBException | RuntimeException e) {
            failToHandle("transfer close", e);
        }
    }

    private void handleTransferStandbyPacket(TransferStandbyPacket p, Object c) {
        // This packet prompts a resend response, if needed.
        try {
            PlayerSession remote = session.getRemote(c);
            TransferInbox inbox = session.transfers.getInbox(remote.sessionID, p.transactionID);
            if (inbox == null) throw new NullPointerException("No inbox for this session + transaction");

            TransferResendPacket packet = inbox.produceResend();
            if (packet != null) NetworkingService.SERVICE.sendUnchecked(c, packet);
        } catch (FSBException | RuntimeException e) {
            failToHandle("transfer standby", e);
        }
    }

    private void handleTransferOpenPacket(TransferOpenPacket p, Object c) {
        goAway:
        {
            try {
                PlayerSession remote = session.getRemote(c);
                TransferInbox inbox = session.transfers.getInbox(remote.sessionID, p.transactionID);
                if (inbox == null) {
                    session.logger.warn(
                            "Failed transfer open attempt (remote {}, {}), nothing to write chunks into",
                            remote, p.transactionID
                    );
                    break goAway;
                }
                Boolean allowed = events().transferBegin.dispatch(new FSBServerEvents.TransferBegin(p, remote, inbox), session);
                if (allowed == null) throw EventResultException.noResult("transferBegin", Boolean.class, null, null);
                if (!allowed) {
                    FSB.LOGGER.info(
                            "Transfer begin rejected by event handler: {} into {} ({})",
                            remote.blame(),
                            p.transactionID,
                            inbox
                    );
                    inbox.maybeReject("transferBegin event handler rejected open request");
                    break goAway;
                }

                FSB.LOGGER.info(
                        "Transfer (receive) begins: {} -> {} ({})",
                        remote.blame(),
                        p.transactionID,
                        inbox
                );
                // OK!
                NetworkingService.SERVICE.sendUnchecked(c, new TransferAcceptPacket(p.transactionID));
                return;
            } catch (FSBArgumentException e) {
                session.logger.warn(
                        "Failed transfer open attempt (remote {}, {}), missing remote registration",
                        c, p.transactionID
                );
                // Fall through to reject
            }
        }
        // If we don't have something valid, just echo the same ID back in a rejection.
        if (!NetworkingService.SERVICE.trySend(c, new TransferClosePacketR2S(p.transactionID, false)))
            session.logger.warn(
                    "transfer rejected and the connection object wasn't valid (was {})",
                    c.getClass().getName()
            );
    }

    private FSBServerEvents events() {
        return session.eventBus;
    }

    private void handleTransferAcceptPacket(TransferAcceptPacket p, Object c) {
        PlayerSession remote;
        try {
            remote = session.getRemote(c);
            TransferOutbox outbox = session.transfers.getOutbox(remote.sessionID, p.transactionID);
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
        } catch (FSBArgumentException e) {
            failToHandle("begin upload request", e);
            return;
        }
        try {
            Boolean result = events().uploadBefore.dispatch(wrap(p, remote), session);
            if (result == null) throw EventResultException.noResult("uploadBefore", Boolean.class, null, null);
            if (!result) {
                FSB.LOGGER.info(
                        "upload cancelled by event handler: {} upload into slot '{}' (remote tx {})",
                        remote.blame(),
                        p.avatarSlot,
                        p.transferId
                );
                return;
            }
            TransferInbox inbox = session.transfers.newInboxFromMapping(remote.sessionID, p.transferId, p.properties);
            session.uploads.register(inbox.localID, p, remote);

            NetworkingService.SERVICE.sendUnchecked(
                    c,
                    new S2CUploadResponsePacket(S2CUploadResponsePacket.Status.CONTINUE, "ok")
            );
        } catch (FSBStateException e) {
            failToHandle("begin upload request", e);
        }
    }
}
