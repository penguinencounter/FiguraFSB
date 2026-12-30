package org.figuramc.fsb2.api.packets.transfer;

import org.figuramc.fsb2.api.packets.IFriendlyByteBuf;
import org.figuramc.fsb2.api.packets.Packets;
import org.figuramc.fsb2.api.utils.Identifier;

import static org.figuramc.fsb2.api.packets.Packets.PacketRecord.rec;

public final class TransferBeginPacket extends SimpleTransferPacket<TransferBeginPacket> {
    public static final Packets.PacketRecord<TransferBeginPacket> REC = rec(
            Identifier.fsb("transfer/begin"),
            TransferBeginPacket::new
    );

    public TransferBeginPacket(int networkedID) {
        super(networkedID);
    }

    public TransferBeginPacket(IFriendlyByteBuf buf, Object context) {
        super(buf, context);
    }

    @Override
    public Packets.PacketRecord<TransferBeginPacket> identify() {
        return REC;
    }

    @Override
    public String toString() {
        return String.format("transfer/begin{#%d}", networkedID);
    }
}
