package net.jnxyp.jarstringdecoupler.classfile;

import net.jnxyp.jarstringdecoupler.code.OpcodeTable;
import net.jnxyp.jarstringdecoupler.constantpool.ConstantPool;
import net.jnxyp.jarstringdecoupler.constantpool.CpInfo;
import net.jnxyp.jarstringdecoupler.constantpool.StringCpInfo;
import net.jnxyp.jarstringdecoupler.report.ClassReport;

import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

final class ClassAnalyzer {
    private final ClassFile classFile;
    private final String path;
    private final ConstantPool constantPool;
    private final Set<Integer> ldcStringIndices = new HashSet<>();
    private final Map<Integer, Integer> stringByUtf8 = new HashMap<>();
    private final Map<Integer, Integer> metadataByUtf8 = new HashMap<>();

    ClassAnalyzer(ClassFile classFile, String path) {
        this.classFile = classFile;
        this.path = path;
        this.constantPool = classFile.constantPool();
    }

    ClassReport analyze() {
        ClassReport report = new ClassReport(path, classFile.majorVersion(),
                classFile.constantPoolCountBefore(), classFile.constantPoolCountAfter());
        countConstantPoolSharing(report);
        try {
            scanBody(report);
            countLoadedStringUtf8Sharing(report);
        } catch (IOException | RuntimeException e) {
            report.addWarning("scan failed: " + e.getMessage());
        }
        if (classFile.constantPoolCountBefore() >= 60000) {
            report.addWarning("constant pool is close to limit: " + classFile.constantPoolCountBefore());
        }
        return report;
    }

    private void countConstantPoolSharing(ClassReport report) {
        for (int i = 1; i < constantPool.entries().size(); i++) {
            CpInfo info = constantPool.entries().get(i);
            if (info == null) {
                continue;
            }
            if (info instanceof StringCpInfo string) {
                stringByUtf8.merge(string.stringIndex(), 1, Integer::sum);
            } else {
                for (int utf8Ref : info.utf8References()) {
                    metadataByUtf8.merge(utf8Ref, 1, Integer::sum);
                }
            }
        }
        stringByUtf8.forEach((utf8Index, count) -> {
            if (count > 1) {
                report.incrementUtf8SharedByStrings();
            }
        });
        stringByUtf8.keySet().forEach(utf8Index -> {
            if (metadataByUtf8.getOrDefault(utf8Index, 0) > 0) {
                report.incrementUtf8SharedWithMetadata();
            }
        });
    }

    private void countLoadedStringUtf8Sharing(ClassReport report) {
        Set<Integer> reportedStringSharedUtf8 = new HashSet<>();
        Set<Integer> reportedMetadataSharedUtf8 = new HashSet<>();
        for (int stringIndex : ldcStringIndices) {
            StringCpInfo string = constantPool.string(stringIndex);
            int utf8Index = string.stringIndex();
            if (stringByUtf8.getOrDefault(utf8Index, 0) > 1 && reportedStringSharedUtf8.add(utf8Index)) {
                report.incrementLdcUtf8SharedByStrings();
            }
            if (metadataByUtf8.getOrDefault(utf8Index, 0) > 0 && reportedMetadataSharedUtf8.add(utf8Index)) {
                report.incrementLdcUtf8SharedWithMetadata();
            }
        }
    }

    private void scanBody(ClassReport report) throws IOException {
        ClassReader reader = new ClassReader(classFile.rest());
        reader.skip(6); // access_flags, this_class, super_class
        skipU2List(reader); // interfaces
        skipMembers(reader, report);
        skipMembers(reader, report);
        scanAttributes(reader, report, false);
    }

    private void skipMembers(ClassReader reader, ClassReport report) throws IOException {
        int count = reader.readU2();
        for (int i = 0; i < count; i++) {
            reader.skip(6);
            scanAttributes(reader, report, true);
        }
    }

    private void scanAttributes(ClassReader reader, ClassReport report, boolean codeMayAppear) throws IOException {
        int count = reader.readU2();
        for (int i = 0; i < count; i++) {
            int nameIndex = reader.readU2();
            String name = constantPool.utf8(nameIndex).displayText();
            int length = reader.readU4();
            if (codeMayAppear && "Code".equals(name)) {
                scanCodeAttribute(reader.readBytes(length), report);
            } else {
                reader.skip(length);
            }
        }
    }

    private void scanCodeAttribute(byte[] bytes, ClassReport report) throws IOException {
        ClassReader reader = new ClassReader(bytes);
        reader.skip(4); // max_stack, max_locals
        int codeLength = reader.readU4();
        byte[] code = reader.readBytes(codeLength);
        scanCode(code, report);
    }

    private void scanCode(byte[] code, ClassReport report) {
        Map<Integer, Integer> ldcByString = new HashMap<>();
        int offset = 0;
        while (offset < code.length) {
            int opcode = code[offset] & 0xFF;
            int cpIndex = -1;
            if (opcode == 0x12 && offset + 1 < code.length) {
                cpIndex = code[offset + 1] & 0xFF;
            } else if (opcode == 0x13 && offset + 2 < code.length) {
                cpIndex = ((code[offset + 1] & 0xFF) << 8) | (code[offset + 2] & 0xFF);
            }
            if (cpIndex > 0 && constantPool.isString(cpIndex)) {
                report.incrementStringLdcSites();
                ldcStringIndices.add(cpIndex);
                ldcByString.merge(cpIndex, 1, Integer::sum);
            }
            int length = OpcodeTable.lengthAt(code, offset);
            if (length <= 0) {
                length = 1;
            }
            offset += Math.min(length, code.length - offset);
        }
        ldcByString.values().stream()
                .filter(count -> count > 1)
                .forEach(count -> report.incrementSharedStringConstants());
    }

    private void skipU2List(ClassReader reader) throws IOException {
        int count = reader.readU2();
        reader.skip(count * 2);
    }
}
