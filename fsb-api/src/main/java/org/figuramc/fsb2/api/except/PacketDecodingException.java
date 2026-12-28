package org.figuramc.fsb2.api.except;

public class PacketDecodingException extends RuntimeException {
    public PacketDecodingException(String message) {
        super(message);
    }
}
