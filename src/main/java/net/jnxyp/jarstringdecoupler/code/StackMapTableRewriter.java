package net.jnxyp.jarstringdecoupler.code;

import net.jnxyp.jarstringdecoupler.classfile.ClassIo;
import net.jnxyp.jarstringdecoupler.classfile.ClassReader;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.HashSet;
import java.util.Set;

final class StackMapTableRewriter {
    private final OffsetMap offsetMap;
    private final Set<Integer> oldNewInstructions;
    private final Set<Integer> newNewInstructions;

    StackMapTableRewriter(OffsetMap offsetMap, byte[] oldCode, byte[] newCode) throws IOException {
        this.offsetMap = offsetMap;
        this.oldNewInstructions = newInstructionOffsets(oldCode);
        this.newNewInstructions = newInstructionOffsets(newCode);
    }

    private static Set<Integer> newInstructionOffsets(byte[] code) throws IOException {
        Set<Integer> offsets = new HashSet<>();
        for (int offset = 0; offset < code.length;) {
            int length = OpcodeTable.lengthAt(code, offset);
            if (length <= 0 || offset + length > code.length) {
                throw new IOException("invalid instruction length at offset " + offset);
            }
            if (BytecodeIo.u1(code, offset) == 0xBB) offsets.add(offset);
            offset += length;
        }
        return offsets;
    }

    byte[] rewrite(byte[] bytes) throws IOException {
        ClassReader reader = new ClassReader(bytes);
        int frameCount = reader.readU2();
        Frame[] frames = new Frame[frameCount];
        int previousOldOffset = -1;
        for (int i = 0; i < frameCount; i++) {
            Frame frame = readFrame(reader);
            int oldOffset = previousOldOffset + frame.offsetDelta + 1;
            frame.oldOffset = oldOffset;
            frames[i] = frame;
            previousOldOffset = oldOffset;
        }
        if (reader.hasRemaining()) {
            throw new IOException("trailing bytes in StackMapTable: " + reader.remaining());
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ClassIo.writeU2(out, frameCount);
        int previousNewOffset = -1;
        for (Frame frame : frames) {
            int newOffset = offsetMap.map(frame.oldOffset);
            int newDelta = newOffset - previousNewOffset - 1;
            if (newDelta < 0 || newDelta > 65535) {
                throw new IOException("invalid StackMapTable offset_delta: " + newDelta);
            }
            writeFrame(out, frame, newDelta);
            previousNewOffset = newOffset;
        }
        return out.toByteArray();
    }

    private Frame readFrame(ClassReader reader) throws IOException {
        int frameType = reader.readU1();
        if (frameType <= 63) {
            return new Frame(Kind.SAME, frameType, null, null, 0);
        }
        if (frameType <= 127) {
            return new Frame(Kind.SAME_LOCALS_1_STACK, frameType - 64, null, readVerificationTypes(reader, 1), 0);
        }
        if (frameType == 247) {
            int delta = reader.readU2();
            return new Frame(Kind.SAME_LOCALS_1_STACK_EXTENDED, delta, null, readVerificationTypes(reader, 1), 0);
        }
        if (frameType >= 248 && frameType <= 250) {
            int delta = reader.readU2();
            return new Frame(Kind.CHOP, delta, null, null, 251 - frameType);
        }
        if (frameType == 251) {
            int delta = reader.readU2();
            return new Frame(Kind.SAME_EXTENDED, delta, null, null, 0);
        }
        if (frameType >= 252 && frameType <= 254) {
            int delta = reader.readU2();
            return new Frame(Kind.APPEND, delta, readVerificationTypes(reader, frameType - 251), null, frameType - 251);
        }
        if (frameType == 255) {
            int delta = reader.readU2();
            int locals = reader.readU2();
            byte[][] localTypes = readVerificationTypes(reader, locals);
            int stack = reader.readU2();
            byte[][] stackTypes = readVerificationTypes(reader, stack);
            return new Frame(Kind.FULL, delta, localTypes, stackTypes, locals);
        }
        throw new IOException("invalid StackMapTable frame type: " + frameType);
    }

    private byte[][] readVerificationTypes(ClassReader reader, int count) throws IOException {
        byte[][] values = new byte[count][];
        for (int i = 0; i < count; i++) {
            int tag = reader.readU1();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            out.write(tag);
            if (tag == 7) {
                ClassIo.writeU2(out, reader.readU2());
            } else if (tag == 8) {
                // Unlike Object's constant-pool index, Uninitialized stores the NEW bytecode offset.
                int oldOffset = reader.readU2();
                int newOffset = offsetMap.map(oldOffset);
                if (!oldNewInstructions.contains(oldOffset) || !newNewInstructions.contains(newOffset)) {
                    throw new IOException("Uninitialized offset does not reference NEW: " + oldOffset + " -> " + newOffset);
                }
                ClassIo.writeU2(out, newOffset);
            } else if (tag < 0 || tag > 8) {
                throw new IOException("invalid verification_type_info tag: " + tag);
            }
            values[i] = out.toByteArray();
        }
        return values;
    }

    private void writeFrame(ByteArrayOutputStream out, Frame frame, int delta) throws IOException {
        switch (frame.kind) {
            case SAME -> {
                if (delta <= 63) {
                    out.write(delta);
                } else {
                    out.write(251);
                    ClassIo.writeU2(out, delta);
                }
            }
            case SAME_LOCALS_1_STACK, SAME_LOCALS_1_STACK_EXTENDED -> {
                if (delta <= 63) {
                    out.write(64 + delta);
                } else {
                    out.write(247);
                    ClassIo.writeU2(out, delta);
                }
                writeVerificationTypes(out, frame.stack);
            }
            case CHOP -> {
                out.write(251 - frame.count);
                ClassIo.writeU2(out, delta);
            }
            case SAME_EXTENDED -> {
                if (delta <= 63) {
                    out.write(delta);
                } else {
                    out.write(251);
                    ClassIo.writeU2(out, delta);
                }
            }
            case APPEND -> {
                out.write(251 + frame.count);
                ClassIo.writeU2(out, delta);
                writeVerificationTypes(out, frame.locals);
            }
            case FULL -> {
                out.write(255);
                ClassIo.writeU2(out, delta);
                ClassIo.writeU2(out, frame.locals.length);
                writeVerificationTypes(out, frame.locals);
                ClassIo.writeU2(out, frame.stack.length);
                writeVerificationTypes(out, frame.stack);
            }
        }
    }

    private void writeVerificationTypes(ByteArrayOutputStream out, byte[][] types) {
        if (types == null) {
            return;
        }
        for (byte[] type : types) {
            out.writeBytes(type);
        }
    }

    private enum Kind {
        SAME,
        SAME_LOCALS_1_STACK,
        SAME_LOCALS_1_STACK_EXTENDED,
        CHOP,
        SAME_EXTENDED,
        APPEND,
        FULL
    }

    private static final class Frame {
        private final Kind kind;
        private final int offsetDelta;
        private final byte[][] locals;
        private final byte[][] stack;
        private final int count;
        private int oldOffset;

        private Frame(Kind kind, int offsetDelta, byte[][] locals, byte[][] stack, int count) {
            this.kind = kind;
            this.offsetDelta = offsetDelta;
            this.locals = locals;
            this.stack = stack;
            this.count = count;
        }
    }
}
