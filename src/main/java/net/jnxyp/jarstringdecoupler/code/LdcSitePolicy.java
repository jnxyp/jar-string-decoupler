package net.jnxyp.jarstringdecoupler.code;

import net.jnxyp.jarstringdecoupler.constantpool.ConstantPool;
import net.jnxyp.jarstringdecoupler.constantpool.CpInfo;
import net.jnxyp.jarstringdecoupler.constantpool.StringCpInfo;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class LdcSitePolicy {
    private final ConstantPool constantPool;
    private final Map<Integer, Integer> ldcReferencesByString;
    private final Map<Integer, Integer> nonLdcReferencesByString;
    private final Map<Integer, Integer> stringReferencesByUtf8 = new HashMap<>();
    private final Set<Integer> utf8ReferencedByMetadata = new HashSet<>();

    public LdcSitePolicy(
            ConstantPool constantPool,
            Map<Integer, Integer> ldcReferencesByString,
            Map<Integer, Integer> nonLdcReferencesByString
    ) {
        this.constantPool = constantPool;
        this.ldcReferencesByString = ldcReferencesByString;
        this.nonLdcReferencesByString = nonLdcReferencesByString;
        collectConstantPoolReferences();
    }

    public boolean needsRewrite(int stringIndex) {
        StringCpInfo string = constantPool.string(stringIndex);
        int allStringReferences = ldcReferencesByString.getOrDefault(stringIndex, 0)
                + nonLdcReferencesByString.getOrDefault(stringIndex, 0);
        return allStringReferences > 1
                || stringReferencesByUtf8.getOrDefault(string.stringIndex(), 0) > 1
                || utf8ReferencedByMetadata.contains(string.stringIndex());
    }

    private void collectConstantPoolReferences() {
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
    }
}
