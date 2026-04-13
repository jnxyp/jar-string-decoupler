package net.jnxyp.jarstringdecoupler.verify;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Opcodes;

public final class AsmVerifier {
    public void verify(byte[] classBytes, String path) {
        try {
            ClassReader reader = new ClassReader(classBytes);
            reader.accept(new ClassVisitor(Opcodes.ASM9) {
            }, 0);
        } catch (RuntimeException e) {
            throw new IllegalStateException("ASM verification failed for " + path + ": " + e.getMessage(), e);
        }
    }
}
