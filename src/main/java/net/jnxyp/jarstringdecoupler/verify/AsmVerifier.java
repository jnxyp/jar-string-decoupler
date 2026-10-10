package net.jnxyp.jarstringdecoupler.verify;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.List;

public final class AsmVerifier {
    public void verify(byte[] classBytes, String path) {
        try {
            ClassReader reader = new ClassReader(classBytes);
            ClassNode node = new ClassNode(Opcodes.ASM9);
            reader.accept(node, 0);
            // Structural verification only: no class loading or frame recomputation.
            for (MethodNode method : node.methods) {
                for (AbstractInsnNode instruction : method.instructions) {
                    if (instruction instanceof FrameNode frame) {
                        verifyUninitialized(frame.local, method);
                        verifyUninitialized(frame.stack, method);
                    }
                }
            }
        } catch (RuntimeException e) {
            throw new IllegalStateException("ASM verification failed for " + path + ": " + e.getMessage(), e);
        }
    }

    private static void verifyUninitialized(List<Object> types, MethodNode method) {
        if (types == null) return;
        for (Object type : types) {
            if (!(type instanceof LabelNode label)) continue;
            AbstractInsnNode instruction = label;
            while (instruction != null && instruction.getOpcode() < 0) instruction = instruction.getNext();
            if (instruction == null || instruction.getOpcode() != Opcodes.NEW) {
                throw new IllegalArgumentException("Uninitialized offset does not reference NEW in " + method.name + method.desc);
            }
        }
    }
}
