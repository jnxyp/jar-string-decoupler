package net.jnxyp.jarstringdecoupler.classfile;

import net.jnxyp.jarstringdecoupler.constantpool.ConstantPool;
import net.jnxyp.jarstringdecoupler.constantpool.CpInfo;
import net.jnxyp.jarstringdecoupler.constantpool.StringCpInfo;
import net.jnxyp.jarstringdecoupler.report.ClassReport;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class StringConstantsDecoupler {
    public boolean decouple(ClassFile classFile, ClassReport report, boolean failOnOverflow) {
        ConstantPool constantPool = classFile.constantPool();
        Map<Integer, Integer> stringReferencesByUtf8 = new HashMap<>();
        Set<Integer> utf8ReferencedByMetadata = new HashSet<>();
        for (int i = 1; i < constantPool.entries().size(); i++) {
            CpInfo info = constantPool.entries().get(i);
            if (info instanceof StringCpInfo string) {
                stringReferencesByUtf8.merge(string.stringIndex(), 1, Integer::sum);
            } else if (info != null) {
                for (int utf8Reference : info.utf8References()) {
                    utf8ReferencedByMetadata.add(utf8Reference);
                }
            }
        }

        int rewritesNeeded = 0;
        for (CpInfo info : constantPool.entries()) {
            if (info instanceof StringCpInfo string && needsRewrite(string, stringReferencesByUtf8, utf8ReferencedByMetadata)) {
                rewritesNeeded++;
            }
        }
        if (rewritesNeeded == 0) {
            return false;
        }

        if (constantPool.constantPoolCount() + rewritesNeeded > 65535) {
            String message = "constant pool overflow: need " + rewritesNeeded
                    + " new Utf8 constants, current count " + constantPool.constantPoolCount();
            if (failOnOverflow) {
                throw new IllegalStateException(message);
            }
            report.addWarning(message);
            return false;
        }

        boolean modified = false;
        int originalCount = constantPool.constantPoolCount();
        for (int i = 1; i < originalCount; i++) {
            CpInfo info = constantPool.entries().get(i);
            if (info instanceof StringCpInfo string && needsRewrite(string, stringReferencesByUtf8, utf8ReferencedByMetadata)) {
                int newUtf8Index = constantPool.addUtf8Copy(string.stringIndex());
                string.setStringIndex(newUtf8Index);
                report.incrementNewUtf8Constants();
                modified = true;
            }
        }
        report.setModified(modified);
        report.setConstantPoolCountAfter(constantPool.constantPoolCount());
        return modified;
    }

    private boolean needsRewrite(
            StringCpInfo string,
            Map<Integer, Integer> stringReferencesByUtf8,
            Set<Integer> utf8ReferencedByMetadata
    ) {
        return stringReferencesByUtf8.getOrDefault(string.stringIndex(), 0) > 1
                || utf8ReferencedByMetadata.contains(string.stringIndex());
    }
}
