package net.jnxyp.jarstringdecoupler.classfile;

import net.jnxyp.jarstringdecoupler.constantpool.ConstantPool;
import net.jnxyp.jarstringdecoupler.report.ClassReport;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;

public final class ClassFile {
    private final int minorVersion;
    private final int majorVersion;
    private final ConstantPool constantPool;
    private final byte[] rest;
    private final int constantPoolCountBefore;

    ClassFile(int minorVersion, int majorVersion, ConstantPool constantPool, byte[] rest, int constantPoolCountBefore) {
        this.minorVersion = minorVersion;
        this.majorVersion = majorVersion;
        this.constantPool = constantPool;
        this.rest = rest;
        this.constantPoolCountBefore = constantPoolCountBefore;
    }

    public int majorVersion() {
        return majorVersion;
    }

    public int constantPoolCountBefore() {
        return constantPoolCountBefore;
    }

    public int constantPoolCountAfter() {
        return constantPool.constantPoolCount();
    }

    public ConstantPool constantPool() {
        return constantPool;
    }

    public byte[] rest() {
        return Arrays.copyOf(rest, rest.length);
    }

    public ClassFile withRest(byte[] newRest) {
        return new ClassFile(minorVersion, majorVersion, constantPool, Arrays.copyOf(newRest, newRest.length), constantPoolCountBefore);
    }

    public byte[] toBytes() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ClassIo.writeU4(out, 0xCAFEBABE);
        ClassIo.writeU2(out, minorVersion);
        ClassIo.writeU2(out, majorVersion);
        constantPool.write(out);
        out.write(rest);
        return out.toByteArray();
    }

    public ClassReport analyze(String path) {
        return new ClassAnalyzer(this, path).analyze();
    }
}
