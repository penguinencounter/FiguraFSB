package org.figuramc.fsb2.api.packets.transfer;

import org.figuramc.fsb2.api.packets.IFriendlyByteBuf;
import org.figuramc.fsb2.api.packets.Packets;
import org.figuramc.fsb2.api.utils.Identifier;
import org.jetbrains.annotations.NotNull;

import java.nio.charset.StandardCharsets;

import static org.figuramc.fsb2.api.packets.Packets.PacketRecord.rec;

public final class TransferCompletePacket extends SimpleTransferPacket<TransferCompletePacket> {
    public static final Packets.PacketRecord<TransferCompletePacket> REC = rec(
            Identifier.fsb("transfer/complete"),
            TransferCompletePacket::new
    );

    public final boolean isSuccess;
    public final @NotNull String reason;

    public TransferCompletePacket(int networkedID, boolean isSuccess, @NotNull String reason) {
        super(networkedID);
        this.isSuccess = isSuccess;
        this.reason = reason;
    }

    public TransferCompletePacket(IFriendlyByteBuf buf, Object context) {
        super(buf, context);
        isSuccess = buf.readByte() > 0;
        reason = new String(buf.readByteArray(0x10000), StandardCharsets.UTF_8);
    }

    @Override
    public void write(IFriendlyByteBuf buf) {
        super.write(buf);
        buf.writeByte(isSuccess ? 1 : 0);
        byte[] bytes = reason.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > 0x10000) bytes = "(message text too long, sorry!)".getBytes(StandardCharsets.UTF_8);
        buf.writeByteArray(bytes);
    }

    @Override
    public Packets.PacketRecord<TransferCompletePacket> identify() {
        return REC;
    }

    @Override
    public String toString() {
        if (isSuccess)
            return String.format("transfer/complete{#%d: SUCCESS: %s}", networkedID, reason);
        else
            return String.format("transfer/complete{#%d: REJECTED: %s}", networkedID, reason);
    }
}
