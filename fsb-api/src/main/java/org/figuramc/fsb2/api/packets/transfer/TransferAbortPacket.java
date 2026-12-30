package org.figuramc.fsb2.api.packets.transfer;

import org.figuramc.fsb2.api.packets.IFriendlyByteBuf;
import org.figuramc.fsb2.api.packets.Packets;
import org.figuramc.fsb2.api.utils.Identifier;

import static org.figuramc.fsb2.api.packets.Packets.PacketRecord.rec;

public final class TransferAbortPacket extends SimpleTransferPacket<TransferAbortPacket> {
    public static final Packets.PacketRecord<TransferAbortPacket> REC = rec(
            Identifier.fsb("transfer/abort"),
            TransferAbortPacket::new
    );

    public TransferAbortPacket(int networkedID) {
        super(networkedID);
    }

    public TransferAbortPacket(IFriendlyByteBuf buf, Object context) {
        super(buf, context);
    }

    @Override
    public Packets.PacketRecord<TransferAbortPacket> identify() {
        return REC;
    }

    @Override
    public String toString() {
        return String.format("transfer/abort{#%d}", networkedID);
    }
}
