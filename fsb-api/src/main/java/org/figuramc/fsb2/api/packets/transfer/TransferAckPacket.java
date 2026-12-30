package org.figuramc.fsb2.api.packets.transfer;

import org.figuramc.fsb2.api.packets.IFriendlyByteBuf;
import org.figuramc.fsb2.api.packets.Packets;
import org.figuramc.fsb2.api.utils.Identifier;

import static org.figuramc.fsb2.api.packets.Packets.PacketRecord.rec;

public final class TransferAckPacket extends SimpleTransferPacket<TransferAckPacket> {
    public static final Packets.PacketRecord<TransferAckPacket> REC = rec(
            Identifier.fsb("transfer/ack"),
            TransferAckPacket::new
    );

    public TransferAckPacket(int networkedID) {
        super(networkedID);
    }

    public TransferAckPacket(IFriendlyByteBuf buf, Object context) {
        super(buf, context);
    }

    @Override
    public Packets.PacketRecord<TransferAckPacket> identify() {
        return REC;
    }

    @Override
    public String toString() {
        return String.format("transfer/ack{#%d}", networkedID);
    }
}
