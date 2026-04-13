package net.jnxyp.jarstringdecoupler.classfile;

import java.io.IOException;
import java.io.OutputStream;

public final class ClassIo {
    private ClassIo() {
    }

    public static void writeU1(OutputStream out, int value) throws IOException {
        out.write(value & 0xFF);
    }

    public static void writeU2(OutputStream out, int value) throws IOException {
        out.write((value >>> 8) & 0xFF);
        out.write(value & 0xFF);
    }

    public static void writeU4(OutputStream out, long value) throws IOException {
        out.write((int) ((value >>> 24) & 0xFF));
        out.write((int) ((value >>> 16) & 0xFF));
        out.write((int) ((value >>> 8) & 0xFF));
        out.write((int) (value & 0xFF));
    }
}
