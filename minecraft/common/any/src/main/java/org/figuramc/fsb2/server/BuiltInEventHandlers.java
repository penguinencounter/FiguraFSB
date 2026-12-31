package org.figuramc.fsb2.server;

import org.figuramc.fsb2.api.packets.c2s.C2SBeginUploadPacket;
import org.figuramc.fsb2.api.packets.transfer.TransferChunkPacket;
import org.figuramc.fsb2.api.utils.AsyncEventSystem.AsyncFSBReturnableEventHandler;
import org.figuramc.fsb2.api.utils.ImmediateEventSystem.Event;
import org.figuramc.fsb2.api.utils.ImmediateEventSystem.FSBReturnableEventHandler;

import java.util.concurrent.CompletableFuture;

public class BuiltInEventHandlers {
    static void init() {
        FSBServerLifecycleEvents.onServerCreated.register(BuiltInEventHandlers::onServerCreated, 0);
    }

    private static void onServerCreated(FSBServerLifecycleEvents.ServerCreated e, Void ignored) {
        ServerSession session = e.session;
        FSBServerEvents bus = session.eventBus;

        bus.transferBegin.register(BuiltInEventHandlers::allow, 0);
        bus.uploadBefore.register(BuiltInEventHandlers::validateUploadParameters, 0);
        bus.uploadCheck.register(wrapSync(BuiltInEventHandlers::allow), 0);

        // This object will be retained due to closures being handed to `session`.
        new BuiltInPacketHandlers(session).setup();
    }

    private static CompletableFuture<Boolean> validateUploadParameters(
            FSBServerEvents.SimplePacketWrapEvent<C2SBeginUploadPacket> event,
            ServerSession session,
            Boolean previous
    ) {
        boolean result = true;
        int bytesPerChunk = event.packet.properties.totalSize / event.packet.properties.totalNumberOfChunks;
        if (event.packet.properties.totalSize < 0) result = false;
        if (bytesPerChunk > TransferChunkPacket.MAX_CHUNK_SIZE_C2S) {
            FSB.LOGGER.warn("Rejecting upload because {} bpc is greater than the allowed maximum of {} bpc", bytesPerChunk, TransferChunkPacket.MAX_CHUNK_SIZE_C2S);
            result = false;
        }

        // TODO: Check permissions to see if it's too large to upload (make an actual future?)

        return CompletableFuture.completedFuture(previous == null ? result : previous && result);
    }

    private static <E extends Event, C, R> AsyncFSBReturnableEventHandler<E, C, R> wrapSync(FSBReturnableEventHandler<E, C, R> sync) {
        return (e, c, r) -> CompletableFuture.completedFuture(sync.act(e, c, r));
    }

    private static Boolean allow(
            Event event,
            ServerSession session,
            Boolean previous
    ) {
        return previous == null || previous;
    }
}
