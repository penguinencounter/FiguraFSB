package org.figuramc.fsb2.api.transfer;

import org.jetbrains.annotations.NotNull;

import java.util.zip.CRC32;

public final class TransferUtil {
    public static long crc32(byte @NotNull [] data) {
        CRC32 algo = new CRC32();
        algo.update(data, 0, data.length);
        return algo.getValue();
    }
}
