package dev.jarstringdecoupler.constantpool;

import dev.jarstringdecoupler.classfile.ClassIo;
import dev.jarstringdecoupler.classfile.ClassReader;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class ConstantPool {
    private final List<CpInfo> entries;

    private ConstantPool(List<CpInfo> entries) {
        this.entries = entries;
    }

    public static ConstantPool read(ClassReader reader, int constantPoolCount) throws IOException {
        List<CpInfo> entries = new ArrayList<>(constantPoolCount);
        entries.add(null);
        for (int index = 1; index < constantPoolCount; index++) {
            int tag = reader.readU1();
            switch (tag) {
                case 1 -> {
                    int length = reader.readU2();
                    entries.add(new Utf8CpInfo(reader.readBytes(length)));
                }
                case 3, 4 -> entries.add(new RawCpInfo(tag, reader.readBytes(4)));
                case 5, 6 -> {
                    entries.add(new RawCpInfo(tag, reader.readBytes(8)));
                    entries.add(null);
                    index++;
                }
                case 7, 16, 19, 20 -> {
                    byte[] payload = reader.readBytes(2);
                    entries.add(new RawCpInfo(tag, payload, u2(payload, 0)));
                }
                case 8 -> entries.add(new StringCpInfo(reader.readU2()));
                case 9, 10, 11, 17, 18 -> entries.add(new RawCpInfo(tag, reader.readBytes(4)));
                case 12 -> {
                    byte[] payload = reader.readBytes(4);
                    entries.add(new RawCpInfo(tag, payload, u2(payload, 0), u2(payload, 2)));
                }
                case 15 -> entries.add(new RawCpInfo(tag, reader.readBytes(3)));
                default -> throw new IOException("unsupported constant pool tag " + tag + " at index " + index);
            }
        }
        return new ConstantPool(entries);
    }

    public int constantPoolCount() {
        return entries.size();
    }

    public List<CpInfo> entries() {
        return Collections.unmodifiableList(entries);
    }

    public CpInfo get(int index) {
        if (index <= 0 || index >= entries.size()) {
            throw new IllegalArgumentException("invalid constant pool index: " + index);
        }
        CpInfo info = entries.get(index);
        if (info == null) {
            throw new IllegalArgumentException("constant pool index points to a long/double padding slot: " + index);
        }
        return info;
    }

    public Utf8CpInfo utf8(int index) {
        CpInfo info = get(index);
        if (!(info instanceof Utf8CpInfo utf8)) {
            throw new IllegalArgumentException("constant pool index " + index + " is not CONSTANT_Utf8");
        }
        return utf8;
    }

    public StringCpInfo string(int index) {
        CpInfo info = get(index);
        if (!(info instanceof StringCpInfo string)) {
            throw new IllegalArgumentException("constant pool index " + index + " is not CONSTANT_String");
        }
        return string;
    }

    public boolean isString(int index) {
        return index > 0 && index < entries.size() && entries.get(index) instanceof StringCpInfo;
    }

    public int addUtf8Copy(int utf8Index) {
        Utf8CpInfo source = utf8(utf8Index);
        return add(new Utf8CpInfo(source.bytes()));
    }

    public int addString(int utf8Index) {
        return add(new StringCpInfo(utf8Index));
    }

    private int add(CpInfo info) {
        if (entries.size() >= 65535) {
            throw new IllegalStateException("constant pool overflow");
        }
        entries.add(info);
        return entries.size() - 1;
    }

    public void write(OutputStream out) throws IOException {
        ClassIo.writeU2(out, entries.size());
        for (int i = 1; i < entries.size(); i++) {
            CpInfo info = entries.get(i);
            if (info != null) {
                info.write(out);
            }
        }
    }

    public byte[] toBytesWithCount() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        write(out);
        return out.toByteArray();
    }

    private static int u2(byte[] bytes, int offset) {
        return ((bytes[offset] & 0xFF) << 8) | (bytes[offset + 1] & 0xFF);
    }
}
