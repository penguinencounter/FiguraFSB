package org.figuramc.fsb2.api.transfer;

import org.figuramc.fsb2.api.except.FSBInvalidDataException;
import org.figuramc.fsb2.api.except.FSBStateException;
import org.figuramc.fsb2.api.packets.transfer.TransferBeginPacket;
import org.figuramc.fsb2.api.packets.transfer.TransferChunkPacket;
import org.figuramc.fsb2.api.utils.Pair;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Range;

import java.util.BitSet;

import static org.figuramc.fsb2.api.packets.transfer.TransferChunkPacket.MAX_CHUNK_SIZE;

/**
 * State data for an outbound transfer.
 */
public class TransferOutbox {
    public enum State {
        WAITING_TO_START,
        STREAMING,
        WAITING_TO_FINISH,
        SUCCESS,
        FAILURE
    }

    public State getState() {
        return state;
    }

    private State state = State.WAITING_TO_START;

    public final int localID;
    /**
     * (clientID, remoteTransferID)
     * null on clients
     */
    public Pair<Integer, Integer> remoteID = null;

    public final int totalSize;
    public final int totalNumberOfChunks;

    private final byte[][] chunks;
    private final long[] chunkCRC;
    private final long overallCRC;

    private final BitSet wantedChunks;

    /**
     * Returns (number of chunks, number of full chunks).
     */
    public static Pair<Integer, Integer> countChunks(int dataLength, int targetSizePerChunk) {
        // KEEP IN SYNC WITH splitChunks BELOW
        int numberOfChunks = dataLength / targetSizePerChunk;
        int numberOfFullChunks = numberOfChunks;
        // round up the number of chunks
        int extra = dataLength % targetSizePerChunk;
        if (extra > 0) numberOfChunks++;

        return new Pair<>(numberOfChunks, numberOfFullChunks);
    }

    public static byte[][] splitChunks(byte @NotNull [] data, int targetSizePerChunk) {
        // KEEP IN SYNC WITH countChunks ABOVE
        int numberOfChunks = data.length / targetSizePerChunk;
        int numberOfFullChunks = numberOfChunks;
        // round up the number of chunks
        int extra = data.length % targetSizePerChunk;
        if (extra > 0) numberOfChunks++;

        byte[][] chunks = new byte[numberOfChunks][];
        int c = 0;
        for (int i = 0; i < numberOfFullChunks; i++, c += targetSizePerChunk) {
            byte[] chunk = new byte[targetSizePerChunk];
            System.arraycopy(data, c, chunk, 0, targetSizePerChunk);
            chunks[i] = chunk;
        }

        if (extra > 0) {
            byte[] remainder = new byte[extra];
            System.arraycopy(data, c, remainder, 0, extra);
            chunks[numberOfFullChunks] = remainder;
        }

        return chunks;
    }

    /**
     * Create an Outbox.
     *
     * @param localID            local transfer ID
     * @param data               data with intent to send
     * @param targetSizePerChunk chunk size per packet
     */
    public TransferOutbox(
            int localID,
            byte @NotNull [] data,
            @Range(from = 0, to = MAX_CHUNK_SIZE) int targetSizePerChunk
    ) {
        // (this is a runtime check for the annotated constraint)
        //noinspection ConstantValue
        if (targetSizePerChunk < 0 || targetSizePerChunk > MAX_CHUNK_SIZE)
            throw new IllegalArgumentException(String.format("Chunks cannot be more than %d in length, or negative", MAX_CHUNK_SIZE));
        this.localID = localID;
        this.overallCRC = TransferUtil.crc32(data);
        this.chunks = splitChunks(data, targetSizePerChunk);
        this.totalNumberOfChunks = chunks.length;
        this.chunkCRC = new long[totalNumberOfChunks];
        for (int i = 0; i < totalNumberOfChunks; i++) this.chunkCRC[i] = TransferUtil.crc32(this.chunks[i]);
        this.totalSize = data.length;
        this.wantedChunks = new BitSet();
        this.wantedChunks.set(0, totalNumberOfChunks);
    }

    /**
     * Basically, whichever ID the client has.
     */
    public int getNetworkedID() {
        if (remoteID == null) return localID;
        return remoteID.b; // (remoteID, remoteTransferID)
    }

    public TransferProperties toProperties() {
        return new TransferProperties(
                totalSize,
                totalNumberOfChunks,
                overallCRC
        );
    }

    public TransferBeginPacket produceHeader() {
        return new TransferBeginPacket(getNetworkedID());
    }

    public TransferChunkPacket produceChunk(int index) {
        byte[] chunk = this.chunks[index];
        long crc = this.chunkCRC[index];
        try {
            return new TransferChunkPacket(getNetworkedID(), index, crc, chunk);
        } catch (FSBInvalidDataException e) {
            throw new RuntimeException(e); // Should be guarded by constructor exception
        }
    }

    public void accepted() throws FSBStateException {
        if (state == State.WAITING_TO_START) state = State.STREAMING;
        else throw new FSBStateException("Not in a state to do that");
    }
}
