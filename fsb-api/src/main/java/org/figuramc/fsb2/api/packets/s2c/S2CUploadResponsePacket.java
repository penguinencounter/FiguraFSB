package org.figuramc.fsb2.api.packets.s2c;

import org.figuramc.fsb2.api.packets.IFriendlyByteBuf;
import org.figuramc.fsb2.api.packets.Packets;
import org.figuramc.fsb2.api.packets.transfer.SimpleTransferPacket;
import org.figuramc.fsb2.api.utils.Identifier;
import org.jetbrains.annotations.NotNull;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;

import static org.figuramc.fsb2.api.packets.Packets.PacketRecord.rec;

public final class S2CUploadResponsePacket extends SimpleTransferPacket<S2CUploadResponsePacket> {
    public static final Packets.PacketRecord<S2CUploadResponsePacket> REC = rec(
            Identifier.fsb("s2c/upload_response"),
            S2CUploadResponsePacket::new
    );

    public enum Status {
        // Do not re-use identifiers. Used: 1, 2, 3
        REJECT(1),
        CONTINUE(2),
        COMPLETE(3);

        public final byte ident;

        Status(int ident) {
            this.ident = (byte) ident;
        }
    }

    public static final HashMap<Byte, Status> statusDecode;

    @NotNull
    public final Status status;
    @NotNull
    public final String message;

    public S2CUploadResponsePacket(int networkedID, @NotNull Status status, @NotNull String message) {
        super(networkedID);
        this.status = status;
        this.message = message;
    }

    public S2CUploadResponsePacket(IFriendlyByteBuf buf, Object context) {
        super(buf, context);
        this.status = statusDecode.get(buf.readByte());
        this.message = new String(buf.readByteArray(0x10000), StandardCharsets.UTF_8);
    }

    @Override
    public void write(IFriendlyByteBuf buf) {
        super.write(buf);
        buf.writeByte(status.ident);
        byte[] bytes = message.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > 0x10000) bytes = "(message text too long, sorry!)".getBytes(StandardCharsets.UTF_8);
        buf.writeByteArray(bytes);
    }

    @Override
    public Packets.PacketRecord<S2CUploadResponsePacket> identify() {
        return REC;
    }

    static {
        statusDecode = new HashMap<>();
        for (Status value : Status.values()) {
            statusDecode.put(value.ident, value);
        }
    }

    @Override
    public String toString() {
        return String.format("s2c/upload_response{%s: %s}", status, message);
    }
}
