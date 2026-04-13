package dev.jarstringdecoupler.classfile;

import java.io.IOException;
import java.util.Arrays;

public final class ClassReader {
    private final byte[] bytes;
    private int position;

    public ClassReader(byte[] bytes) {
        this.bytes = bytes;
    }

    public int position() {
        return position;
    }

    public boolean hasRemaining() {
        return position < bytes.length;
    }

    public int remaining() {
        return bytes.length - position;
    }

    public int readU1() throws IOException {
        ensure(1);
        return bytes[position++] & 0xFF;
    }

    public int readU2() throws IOException {
        ensure(2);
        int value = ((bytes[position] & 0xFF) << 8) | (bytes[position + 1] & 0xFF);
        position += 2;
        return value;
    }

    public int readU4() throws IOException {
        ensure(4);
        int value = ((bytes[position] & 0xFF) << 24)
                | ((bytes[position + 1] & 0xFF) << 16)
                | ((bytes[position + 2] & 0xFF) << 8)
                | (bytes[position + 3] & 0xFF);
        position += 4;
        return value;
    }

    public long readU4Long() throws IOException {
        return Integer.toUnsignedLong(readU4());
    }

    public byte[] readBytes(int length) throws IOException {
        ensure(length);
        byte[] result = Arrays.copyOfRange(bytes, position, position + length);
        position += length;
        return result;
    }

    public void skip(int length) throws IOException {
        ensure(length);
        position += length;
    }

    private void ensure(int length) throws IOException {
        if (length < 0 || position + length > bytes.length) {
            throw new IOException("truncated class file");
        }
    }
}
