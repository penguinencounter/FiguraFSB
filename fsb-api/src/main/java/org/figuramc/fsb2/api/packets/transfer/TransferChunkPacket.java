package org.figuramc.fsb2.api.packets.transfer;

import org.figuramc.fsb2.api.except.FSBInvalidDataException;
import org.figuramc.fsb2.api.except.PacketDecodingException;
import org.figuramc.fsb2.api.packets.IFriendlyByteBuf;
import org.figuramc.fsb2.api.packets.Packets;
import org.figuramc.fsb2.api.transfer.TransferUtil;
import org.figuramc.fsb2.api.utils.Identifier;

import static org.figuramc.fsb2.api.packets.Packets.PacketRecord.rec;

public final class TransferChunkPacket extends SimpleTransferPacket<TransferChunkPacket> {
    public static final Packets.PacketRecord<TransferChunkPacket> REC = rec(
            Identifier.fsb("transfer/chunk"),
            TransferChunkPacket::new
    );
    public static final int MAX_CHUNK_SIZE_S2C = 0x10_0000;
    public static final int MAX_CHUNK_SIZE_C2S = 32_700;  // server kicks us if we send over 32768 bytes smh

    public static final String MAX_CHUNK_ERROR_ENC = "Can't encode chunk of length %d (maximum %d bytes per chunk)";
    public static final String MAX_CHUNK_ERROR_DEC = "Refusing to process transfer chunk with apparently %d length (maximum %d bytes per chunk)";

    public final int chunkID;
    public final long chunkCRC;
    public final byte[] data;

    public TransferChunkPacket(int networkedID,
                               int chunkID,
                               long chunkCRC,
                               byte[] data) throws FSBInvalidDataException {
        super(networkedID);
        this.chunkID = chunkID;
        this.chunkCRC = chunkCRC;
        this.data = data;
        // Max size is 1 MiB
        if (data.length > MAX_CHUNK_SIZE_S2C)
            throw new FSBInvalidDataException(String.format(MAX_CHUNK_ERROR_ENC, data.length, MAX_CHUNK_SIZE_S2C));
    }

    public TransferChunkPacket(IFriendlyByteBuf buf, Object context) {
        super(buf, context);
        this.chunkID = buf.readInt();
        this.chunkCRC = buf.readInt() & 0x00000000ffffffffL;
        int length = buf.readVarInt();
        if (length > MAX_CHUNK_SIZE_S2C)
            throw new PacketDecodingException(String.format(MAX_CHUNK_ERROR_DEC, length, MAX_CHUNK_SIZE_S2C));
        this.data = buf.readNBytes(length);
    }

    @Override
    public void write(IFriendlyByteBuf buf) {
        super.write(buf);
        buf.writeInt(chunkID);
        buf.writeInt((int) chunkCRC);
        buf.writeVarInt(data.length);
        buf.writeBytes(data);
    }

    public boolean validate() {
        return chunkCRC == TransferUtil.crc32(data);
    }

    @Override
    public Packets.PacketRecord<TransferChunkPacket> identify() {
        return REC;
    }

    @Override
    public String toString() {
        return String.format("transfer/chunk{#%d: chunk %d, %d bytes, crc32=%08x}", networkedID, chunkID, data.length, chunkCRC);
    }
}
