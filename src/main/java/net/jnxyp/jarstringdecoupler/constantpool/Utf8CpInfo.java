package net.jnxyp.jarstringdecoupler.constantpool;

import net.jnxyp.jarstringdecoupler.classfile.ClassIo;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public final class Utf8CpInfo implements CpInfo {
    private final byte[] bytes;

    public Utf8CpInfo(byte[] bytes) {
        this.bytes = Arrays.copyOf(bytes, bytes.length);
    }

    @Override
    public int tag() {
        return 1;
    }

    public byte[] bytes() {
        return Arrays.copyOf(bytes, bytes.length);
    }

    public String displayText() {
        return new String(bytes, StandardCharsets.UTF_8);
    }

    @Override
    public void write(OutputStream out) throws IOException {
        ClassIo.writeU1(out, tag());
        ClassIo.writeU2(out, bytes.length);
        out.write(bytes);
    }
}
