package org.figuramc.fsb2.server;

import org.figuramc.fsb2.api.PlayerSession;
import org.figuramc.fsb2.api.packets.Packet;
import org.figuramc.fsb2.api.packets.c2s.C2SBeginUploadPacket;
import org.figuramc.fsb2.api.packets.transfer.TransferBeginPacket;
import org.figuramc.fsb2.api.transfer.TransferInbox;
import org.figuramc.fsb2.api.utils.AsyncEventSystem.AsyncEventBus;
import org.figuramc.fsb2.api.utils.AsyncEventSystem.AsyncReturnableEventBus;
import org.figuramc.fsb2.api.utils.ImmediateEventSystem;
import org.figuramc.fsb2.api.utils.ImmediateEventSystem.ReturnableEventBus;

import java.util.function.Consumer;

public class FSBServerEvents {
    /**
     * Event handlers, use this if you need the main thread for some reason.
     */
    public final Consumer<Runnable> runOnMainThread;

    public FSBServerEvents(Consumer<Runnable> runOnMainThread) {
        super();
        this.runOnMainThread = runOnMainThread;
    }

    public static <T extends Packet<?>> SimplePacketWrapEvent<T> wrap(T packet, PlayerSession player) {
        return new SimplePacketWrapEvent<>(packet, player);
    }

    public static class SimplePacketWrapEvent<T extends Packet<?>> extends ImmediateEventSystem.Event {
        public final T packet;
        public final PlayerSession player;


        public SimplePacketWrapEvent(T packet, PlayerSession player) {
            this.packet = packet;
            this.player = player;
        }
    }

    public static class TransferBegin extends SimplePacketWrapEvent<TransferBeginPacket> {
        public final TransferInbox inbox;

        public TransferBegin(TransferBeginPacket packet, PlayerSession player, TransferInbox inbox) {
            super(packet, player);
            this.inbox = inbox;
        }
    }

    public static class UploadResultEvent extends ImmediateEventSystem.Event {
        public final TransferInbox inbox;

        public UploadResultEvent(TransferInbox inbox) {
            this.inbox = inbox;
        }
    }

    public ReturnableEventBus<TransferBegin, ServerSession, Boolean> transferBegin = new ReturnableEventBus<>();

    /**
     * Invoked before an upload is allowed to start.
     * Returning `true` allows the upload to proceed.
     * Returning `false` rejects the upload.
     */
    public AsyncReturnableEventBus<SimplePacketWrapEvent<C2SBeginUploadPacket>, ServerSession, Boolean> uploadBefore = new AsyncReturnableEventBus<>();

    /**
     * Invoked after an upload is received, but before it is processed.
     * Returning `true` allows the upload to proceed.
     * Returning `false` rejects the upload.
     */
    public AsyncReturnableEventBus<UploadResultEvent, ServerSession, Boolean> uploadCheck = new AsyncReturnableEventBus<>();

    /**
     * Invoked after an upload fails for some reason.
     */
    public AsyncEventBus<UploadResultEvent, ServerSession> uploadAfterFailed = new AsyncEventBus<>();

//    public DeferredReturnableEventBus<Event, ServerSession, Boolean> uploadCheck = new DeferredReturnableEventBus<>();
}
