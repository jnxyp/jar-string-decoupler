package net.jnxyp.jarstringdecoupler.constantpool;

import net.jnxyp.jarstringdecoupler.classfile.ClassIo;

import java.io.IOException;
import java.io.OutputStream;
import java.util.Arrays;

public final class RawCpInfo implements CpInfo {
    private final int tag;
    private final byte[] payload;
    private final int[] utf8References;

    public RawCpInfo(int tag, byte[] payload, int... utf8References) {
        this.tag = tag;
        this.payload = Arrays.copyOf(payload, payload.length);
        this.utf8References = Arrays.copyOf(utf8References, utf8References.length);
    }

    @Override
    public int tag() {
        return tag;
    }

    @Override
    public int[] utf8References() {
        return Arrays.copyOf(utf8References, utf8References.length);
    }

    @Override
    public void write(OutputStream out) throws IOException {
        ClassIo.writeU1(out, tag);
        out.write(payload);
    }
}
