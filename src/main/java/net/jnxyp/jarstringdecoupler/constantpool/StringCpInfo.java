package net.jnxyp.jarstringdecoupler.constantpool;

import net.jnxyp.jarstringdecoupler.classfile.ClassIo;

import java.io.IOException;
import java.io.OutputStream;

public final class StringCpInfo implements CpInfo {
    private int stringIndex;

    public StringCpInfo(int stringIndex) {
        this.stringIndex = stringIndex;
    }

    @Override
    public int tag() {
        return 8;
    }

    public int stringIndex() {
        return stringIndex;
    }

    public void setStringIndex(int stringIndex) {
        this.stringIndex = stringIndex;
    }

    @Override
    public int[] utf8References() {
        return new int[]{stringIndex};
    }

    @Override
    public void write(OutputStream out) throws IOException {
        ClassIo.writeU1(out, tag());
        ClassIo.writeU2(out, stringIndex);
    }
}
