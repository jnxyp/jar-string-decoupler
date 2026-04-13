package net.jnxyp.jarstringdecoupler.classfile;

import net.jnxyp.jarstringdecoupler.constantpool.ConstantPool;

import java.io.IOException;
import java.util.Arrays;

public final class ClassFileParser {
    public ClassFile parse(byte[] bytes) throws IOException {
        ClassReader reader = new ClassReader(bytes);
        int magic = reader.readU4();
        if (magic != 0xCAFEBABE) {
            throw new IOException("not a class file");
        }
        int minor = reader.readU2();
        int major = reader.readU2();
        int constantPoolCount = reader.readU2();
        ConstantPool constantPool = ConstantPool.read(reader, constantPoolCount);
        byte[] rest = Arrays.copyOfRange(bytes, reader.position(), bytes.length);
        return new ClassFile(minor, major, constantPool, rest, constantPoolCount);
    }
}
