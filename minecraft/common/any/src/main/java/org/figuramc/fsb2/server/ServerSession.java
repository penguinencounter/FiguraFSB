package org.figuramc.fsb2.server;

import org.figuramc.fsb2.api.PlayerSession;
import org.figuramc.fsb2.api.ProtocolSession;
import org.figuramc.fsb2.api.config.ServerIdentification;
import org.figuramc.fsb2.api.packets.s2c.S2CHelloPacket;
import org.figuramc.fsb2.api.transfer.TransferInbox;
import org.figuramc.fsb2.api.transfer.TransferOutbox;
import org.figuramc.fsb2.server.internals.NetworkingService;
import org.figuramc.fsb2.server.uploading.UploadManager;
import org.jetbrains.annotations.Nullable;

public class ServerSession extends ProtocolSession {
    public final ServerScheduler scheduler = new ServerScheduler();
    public final FSBServerEvents eventBus = new FSBServerEvents(scheduler::once);
    public final UploadManager uploads = new UploadManager();
    public final TransferRouter transfers = new TransferRouter();

    /**
     * Default server extension.
     */
    public ServerSession(Object server) {
        super(FSB.LOGGER, server, false);
        prepareServerSessionLogic();
    }

    private void prepareServerSessionLogic() {
        // Occasionally broadcast hellos
        scheduler.enqueue(new ServerScheduler.IntervalTicker(
                () -> {
                    Object server = bindRef.get();
                    if (server == null) return; // server is dead anyway
                    // TODO: Actually store and load configuration
                    NetworkingService.SERVICE.broadcast(
                            server,
                            new S2CHelloPacket(ServerIdentification.defaultValues())
                    );
                }, 100
        ));
    }

    @Override
    public @Nullable TransferOutbox getOutbox(PlayerSession session, int networkTxID) {
        return transfers.getOutbox(session.sessionID, networkTxID);
    }

    @Override
    public @Nullable TransferInbox getInbox(PlayerSession session, int networkTxID) {
        return transfers.getInbox(session.sessionID, networkTxID);
    }
}
