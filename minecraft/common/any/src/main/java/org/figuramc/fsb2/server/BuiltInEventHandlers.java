package org.figuramc.fsb2.server;

import org.figuramc.fsb2.api.packets.c2s.C2SBeginUploadPacket;
import org.figuramc.fsb2.api.packets.transfer.TransferChunkPacket;
import org.figuramc.fsb2.api.utils.ImmediateEventSystem;

import java.util.concurrent.atomic.AtomicReference;

public class BuiltInEventHandlers {
    static void init() {
        FSBServerLifecycleEvents.onServerCreated.register(BuiltInEventHandlers::onServerCreated, 0);
    }

    private static void onServerCreated(FSBServerLifecycleEvents.ServerCreated e, Void ignored) {
        ServerSession session = e.session;
        FSBServerEvents bus = session.eventBus;

        bus.transferBegin.register(BuiltInEventHandlers::allow, 0);
        bus.uploadBefore.register(BuiltInEventHandlers::validateUploadParameters, 0);

        // This object will be retained due to closures being handed to `session`.
        new BuiltInPacketHandlers(session).setup();
    }

    private static void validateUploadParameters(
            FSBServerEvents.SimplePacketWrapEvent<C2SBeginUploadPacket> event,
            ServerSession session,
            AtomicReference<Boolean> out
    ) {
        boolean result = true;
        int bytesPerChunk = event.packet.properties.totalSize / event.packet.properties.totalNumberOfChunks;
        if (event.packet.properties.totalSize < 0) result = false;
        if (bytesPerChunk > TransferChunkPacket.MAX_CHUNK_SIZE) result = false;

        // TODO: Check permissions to see if it's too large to upload (Move this event to async?)

        final boolean result2 = result;

        // Coerce null, or an existing 'true' to 'false' if checks fail
        out.updateAndGet(it -> it == null ? result2 : it && result2);
    }

    private static void allow(
            ImmediateEventSystem.Event event,
            ServerSession session,
            AtomicReference<Boolean> out
    ) {
        out.updateAndGet(it -> it == null || it);
    }
}
