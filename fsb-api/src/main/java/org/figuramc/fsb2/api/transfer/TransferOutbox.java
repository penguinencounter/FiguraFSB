package org.figuramc.fsb2.api.transfer;

import org.figuramc.fsb2.api.except.FSBInvalidDataException;
import org.figuramc.fsb2.api.except.FSBStateException;
import org.figuramc.fsb2.api.packets.transfer.TransferBeginPacket;
import org.figuramc.fsb2.api.packets.transfer.TransferChunkPacket;
import org.figuramc.fsb2.api.utils.Pair;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Range;

import java.util.BitSet;

import static org.figuramc.fsb2.api.packets.transfer.TransferChunkPacket.MAX_CHUNK_SIZE_S2C;


/**
 * State data for an outbound transfer.
 */
public class TransferOutbox {
    public final int localID;
    public final int totalSize;
    public final int totalNumberOfChunks;
    private final byte[][] chunks;
    private final long[] chunkCRC;
    private final long overallCRC;
    private final BitSet wantedChunks;
    /**
     * (clientID, remoteTransferID)
     * null on clients
     */
    public Pair<Integer, Integer> remoteID = null;
    public @Nullable TransferOutboxCallbacks callbacks = null;
    private State state = State.IDLE_ACK;
    private String reason = null;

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
            @Range(from = 0, to = MAX_CHUNK_SIZE_S2C) int targetSizePerChunk
    ) {
        // (this is a runtime check for the annotated constraint)
        //noinspection ConstantValue
        if (targetSizePerChunk < 0 || targetSizePerChunk > MAX_CHUNK_SIZE_S2C)
            throw new IllegalArgumentException(String.format(
                    "Chunks cannot be more than %d in length, or negative",
                    MAX_CHUNK_SIZE_S2C
            ));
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

    public synchronized State getState() {
        return state;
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

    public synchronized @Nullable TransferChunkPacket produceNextChunk() throws FSBStateException {
        if (state != State.SENDING) throw new FSBStateException("wrong state to send chunks");
        int next = this.wantedChunks.nextSetBit(0);
        if (next == -1) return null;
        this.wantedChunks.clear(next);
        int remaining = this.wantedChunks.cardinality();
        int numberSent = totalNumberOfChunks - remaining;
        if (remaining == 0) state = State.IDLE_DONE;
        if (callbacks != null) callbacks.onProgress(this, numberSent, totalNumberOfChunks);
        return produceChunk(next);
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

    public synchronized void accepted() throws FSBStateException {
        if (state == State.IDLE_ACK) {
            state = State.SENDING;
            if (callbacks != null) callbacks.onAcknowledge(this);
        } else throw new FSBStateException("Not in a state to do that");
    }

    public synchronized void reject(String reason) {
        if (state == State.COMPLETE) return;
        if (state == State.REJECTED) return;
        state = State.REJECTED;
        this.reason = reason;
        if (callbacks != null) callbacks.onReject(this, reason);
    }

    public synchronized void complete(String reason) {
        if (state == State.REJECTED) return;
        if (state == State.COMPLETE) return;
        state = State.COMPLETE;
        this.reason = reason;
        if (callbacks != null) callbacks.onComplete(this);
    }

    public synchronized String getReason() {
        return reason;
    }

    public enum State {
        IDLE_ACK,
        SENDING,
        IDLE_DONE,
        COMPLETE,
        REJECTED
    }
}
