package org.figuramc.fsb2.api.packets.transfer;

import org.figuramc.fsb2.api.packets.IFriendlyByteBuf;
import org.figuramc.fsb2.api.packets.Packet;
import org.figuramc.fsb2.api.packets.Packets.PacketRecord;
import org.figuramc.fsb2.api.utils.Identifier;

import static org.figuramc.fsb2.api.packets.Packets.PacketRecord.rec;

/**
 * sender -> receiver.
 * Request to start a transfer in earnest.
 * (Assumes that both parties already know that this transfer is going to happen.)
 */
public final class TransferOpenPacket implements Packet<TransferOpenPacket> {
    public static final PacketRecord<TransferOpenPacket> REC = rec(
            Identifier.fsb("transfer/open"),
            TransferOpenPacket::new
    );
    public final int transactionID;

    public TransferOpenPacket(int transactionID) {
        this.transactionID = transactionID;
    }

    public TransferOpenPacket(IFriendlyByteBuf buf, Object context) {
        this.transactionID = buf.readInt();
    }

    @Override
    public void write(IFriendlyByteBuf buf) {
        buf.writeInt(this.transactionID);
    }

    @Override
    public PacketRecord<TransferOpenPacket> identify() {
        return REC;
    }
}
