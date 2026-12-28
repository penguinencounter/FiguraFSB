package org.figuramc.fsb2.api.packets.transfer;

import org.figuramc.fsb2.api.packets.IFriendlyByteBuf;
import org.figuramc.fsb2.api.packets.Packet;
import org.figuramc.fsb2.api.packets.PacketRegistrationExempt;

@PacketRegistrationExempt
public abstract class SimpleTransferPacket<T extends SimpleTransferPacket<?>> implements Packet<T> {
    public final int networkedID;

    public SimpleTransferPacket(int networkedID) {
        this.networkedID = networkedID;
    }

    public SimpleTransferPacket(IFriendlyByteBuf buf, Object context) {
        this.networkedID = buf.readVarInt();
    }

    @Override
    public void write(IFriendlyByteBuf buf) {
        buf.writeVarInt(networkedID);
    }
}
