package net.jnxyp.jarstringdecoupler.code;

import net.jnxyp.jarstringdecoupler.classfile.ClassIo;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

final class BytecodeIo {
    private BytecodeIo() {
    }

    static int u1(byte[] bytes, int offset) {
        return bytes[offset] & 0xFF;
    }

    static int u2(byte[] bytes, int offset) {
        return ((bytes[offset] & 0xFF) << 8) | (bytes[offset + 1] & 0xFF);
    }

    static int s2(byte[] bytes, int offset) {
        return (short) u2(bytes, offset);
    }

    static int s4(byte[] bytes, int offset) {
        return ((bytes[offset] & 0xFF) << 24)
                | ((bytes[offset + 1] & 0xFF) << 16)
                | ((bytes[offset + 2] & 0xFF) << 8)
                | (bytes[offset + 3] & 0xFF);
    }

    static void writeU1(ByteArrayOutputStream out, int value) {
        out.write(value & 0xFF);
    }

    static void writeU2(ByteArrayOutputStream out, int value) throws IOException {
        ClassIo.writeU2(out, value);
    }

    static void writeS2(ByteArrayOutputStream out, int value) throws IOException {
        if (value < Short.MIN_VALUE || value > Short.MAX_VALUE) {
            throw new IOException("branch offset out of 16-bit range: " + value);
        }
        ClassIo.writeU2(out, value & 0xFFFF);
    }

    static void writeU4(ByteArrayOutputStream out, long value) throws IOException {
        ClassIo.writeU4(out, value);
    }

    static void writeS4(ByteArrayOutputStream out, int value) throws IOException {
        ClassIo.writeU4(out, value);
    }

    static int switchPadding(int opcodeOffset) {
        return (4 - ((opcodeOffset + 1) & 3)) & 3;
    }
}
