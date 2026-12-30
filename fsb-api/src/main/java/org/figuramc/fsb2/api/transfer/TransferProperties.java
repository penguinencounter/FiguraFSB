package org.figuramc.fsb2.api.transfer;

import org.figuramc.fsb2.api.packets.Encodable;
import org.figuramc.fsb2.api.packets.IFriendlyByteBuf;

/**
 * Properties of a (proposed) transfer, with no specific ID
 */
public class TransferProperties implements Encodable {
    public final int totalSize;
    public final int totalNumberOfChunks;
    public final long overallCRC;

    public TransferProperties(int totalSize, int totalNumberOfChunks, long overallCRC) {
        this.totalSize = totalSize;
        this.totalNumberOfChunks = totalNumberOfChunks;
        this.overallCRC = overallCRC;
    }

    public TransferProperties(IFriendlyByteBuf buffer) {
        totalSize = buffer.readInt();
        totalNumberOfChunks = buffer.readInt();
        overallCRC = buffer.readInt() & 0x00000000ffffffffL;
    }

    @Override
    public void write(IFriendlyByteBuf buffer) {
        buffer.writeInt(totalSize);
        buffer.writeInt(totalNumberOfChunks);
        buffer.writeInt((int) overallCRC);
    }

    @Override
    public String toString() {
        return String.format("{size=%d, chunks=%d, crc=%08x}", totalSize, totalNumberOfChunks, overallCRC);
    }
}
