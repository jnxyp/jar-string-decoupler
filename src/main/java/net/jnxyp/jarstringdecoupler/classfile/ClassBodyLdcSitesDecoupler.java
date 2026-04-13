package net.jnxyp.jarstringdecoupler.classfile;

import net.jnxyp.jarstringdecoupler.code.CodeAttributeRewriter;
import net.jnxyp.jarstringdecoupler.code.CodeRewriteResult;
import net.jnxyp.jarstringdecoupler.code.LdcSitePolicy;
import net.jnxyp.jarstringdecoupler.code.OpcodeTable;
import net.jnxyp.jarstringdecoupler.constantpool.ConstantPool;
import net.jnxyp.jarstringdecoupler.report.ClassReport;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

public final class ClassBodyLdcSitesDecoupler {
    public ClassFile decouple(ClassFile classFile, ClassReport report) throws IOException {
        ReferenceCounts counts = scanReferences(classFile);
        LdcSitePolicy policy = new LdcSitePolicy(classFile.constantPool(), counts.ldcReferencesByString, counts.nonLdcReferencesByString);
        RewriteBodyResult result = rewriteBody(classFile, policy, report);
        if (!result.modified) {
            return classFile;
        }
        report.setModified(true);
        report.setConstantPoolCountAfter(classFile.constantPool().constantPoolCount());
        return classFile.withRest(result.rest);
    }

    private ReferenceCounts scanReferences(ClassFile classFile) throws IOException {
        ReferenceCounts counts = new ReferenceCounts();
        ClassReader reader = new ClassReader(classFile.rest());
        reader.skip(6);
        skipInterfaces(reader);
        scanMembers(reader, classFile.constantPool(), counts, false);
        scanMembers(reader, classFile.constantPool(), counts, true);
        return counts;
    }

    private void scanMembers(ClassReader reader, ConstantPool constantPool, ReferenceCounts counts, boolean methods) throws IOException {
        int memberCount = reader.readU2();
        for (int i = 0; i < memberCount; i++) {
            reader.skip(6);
            int attrCount = reader.readU2();
            for (int j = 0; j < attrCount; j++) {
                int nameIndex = reader.readU2();
                String name = constantPool.utf8(nameIndex).displayText();
                int length = reader.readU4();
                byte[] bytes = reader.readBytes(length);
                if (!methods && "ConstantValue".equals(name) && length == 2) {
                    int stringIndex = ((bytes[0] & 0xFF) << 8) | (bytes[1] & 0xFF);
                    if (constantPool.isString(stringIndex)) {
                        counts.nonLdcReferencesByString.merge(stringIndex, 1, Integer::sum);
                    }
                } else if (methods && "Code".equals(name)) {
                    scanCodeAttribute(bytes, constantPool, counts);
                }
            }
        }
    }

    private void scanCodeAttribute(byte[] bytes, ConstantPool constantPool, ReferenceCounts counts) throws IOException {
        ClassReader reader = new ClassReader(bytes);
        reader.skip(4);
        int codeLength = reader.readU4();
        byte[] code = reader.readBytes(codeLength);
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
                counts.ldcReferencesByString.merge(cpIndex, 1, Integer::sum);
            }
            int length = OpcodeTable.lengthAt(code, offset);
            if (length <= 0 || offset + length > code.length) {
                throw new IOException("invalid instruction length at offset " + offset);
            }
            offset += length;
        }
    }

    private RewriteBodyResult rewriteBody(ClassFile classFile, LdcSitePolicy policy, ClassReport report) throws IOException {
        ClassReader reader = new ClassReader(classFile.rest());
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(reader.readBytes(6));
        copyInterfaces(reader, out);
        copyMembers(reader, out);
        boolean modified = rewriteMethods(reader, out, classFile.constantPool(), policy, report);
        out.write(reader.readBytes(reader.remaining()));
        return new RewriteBodyResult(out.toByteArray(), modified);
    }

    private boolean rewriteMethods(
            ClassReader reader,
            ByteArrayOutputStream out,
            ConstantPool constantPool,
            LdcSitePolicy policy,
            ClassReport report
    ) throws IOException {
        boolean modified = false;
        int methodCount = reader.readU2();
        ClassIo.writeU2(out, methodCount);
        CodeAttributeRewriter codeRewriter = new CodeAttributeRewriter(constantPool, policy);
        for (int i = 0; i < methodCount; i++) {
            out.write(reader.readBytes(6));
            int attrCount = reader.readU2();
            ClassIo.writeU2(out, attrCount);
            for (int j = 0; j < attrCount; j++) {
                int nameIndex = reader.readU2();
                int length = reader.readU4();
                byte[] bytes = reader.readBytes(length);
                String name = constantPool.utf8(nameIndex).displayText();
                byte[] rewritten = bytes;
                if ("Code".equals(name)) {
                    CodeRewriteResult result = codeRewriter.rewrite(bytes);
                    rewritten = result.bytes();
                    if (result.modified()) {
                        modified = true;
                        report.addLdcSitesRewritten(result.ldcSitesRewritten());
                        report.addLdcToLdcWConversions(result.ldcToLdcWConversions());
                        report.addNewUtf8Constants(result.newUtf8Constants());
                        report.addNewStringConstants(result.newStringConstants());
                    }
                }
                ClassIo.writeU2(out, nameIndex);
                ClassIo.writeU4(out, rewritten.length);
                out.write(rewritten);
            }
        }
        return modified;
    }

    private void skipInterfaces(ClassReader reader) throws IOException {
        int count = reader.readU2();
        reader.skip(count * 2);
    }

    private void copyInterfaces(ClassReader reader, ByteArrayOutputStream out) throws IOException {
        int count = reader.readU2();
        ClassIo.writeU2(out, count);
        out.write(reader.readBytes(count * 2));
    }

    private void copyMembers(ClassReader reader, ByteArrayOutputStream out) throws IOException {
        int count = reader.readU2();
        ClassIo.writeU2(out, count);
        for (int i = 0; i < count; i++) {
            out.write(reader.readBytes(6));
            int attrCount = reader.readU2();
            ClassIo.writeU2(out, attrCount);
            for (int j = 0; j < attrCount; j++) {
                out.write(reader.readBytes(2));
                int length = reader.readU4();
                ClassIo.writeU4(out, length);
                out.write(reader.readBytes(length));
            }
        }
    }

    private static final class ReferenceCounts {
        private final Map<Integer, Integer> ldcReferencesByString = new HashMap<>();
        private final Map<Integer, Integer> nonLdcReferencesByString = new HashMap<>();
    }

    private record RewriteBodyResult(byte[] rest, boolean modified) {
    }
}
