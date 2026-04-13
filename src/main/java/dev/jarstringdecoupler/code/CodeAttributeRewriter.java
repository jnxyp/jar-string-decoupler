package dev.jarstringdecoupler.code;

import dev.jarstringdecoupler.classfile.ClassIo;
import dev.jarstringdecoupler.classfile.ClassReader;
import dev.jarstringdecoupler.constantpool.ConstantPool;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class CodeAttributeRewriter {
    private final ConstantPool constantPool;
    private final LdcSitePolicy policy;

    public CodeAttributeRewriter(ConstantPool constantPool, LdcSitePolicy policy) {
        this.constantPool = constantPool;
        this.policy = policy;
    }

    public CodeRewriteResult rewrite(byte[] attributeBytes) throws IOException {
        ClassReader reader = new ClassReader(attributeBytes);
        int maxStack = reader.readU2();
        int maxLocals = reader.readU2();
        int codeLength = reader.readU4();
        byte[] code = reader.readBytes(codeLength);

        ParsedCode parsed = parseCode(code);
        if (parsed.ldcSitesRewritten == 0) {
            return new CodeRewriteResult(attributeBytes, 0, 0, 0, 0);
        }

        byte[] newCode = writeCode(code, parsed.instructions, parsed.offsetMap);
        byte[] exceptionTable = rewriteExceptionTable(reader, parsed.offsetMap);
        byte[] nestedAttributes = rewriteNestedAttributes(reader, parsed.offsetMap, code.length, newCode.length);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ClassIo.writeU2(out, maxStack);
        ClassIo.writeU2(out, maxLocals);
        ClassIo.writeU4(out, newCode.length);
        out.write(newCode);
        out.write(exceptionTable);
        out.write(nestedAttributes);
        return new CodeRewriteResult(out.toByteArray(), parsed.ldcSitesRewritten, parsed.ldcToLdcWConversions,
                parsed.newUtf8Constants, parsed.newStringConstants);
    }

    private ParsedCode parseCode(byte[] code) throws IOException {
        List<Instruction> instructions = new ArrayList<>();
        OffsetMap offsetMap = new OffsetMap();
        int oldOffset = 0;
        int newOffset = 0;
        int rewritten = 0;
        int ldcToLdcW = 0;
        int newUtf8 = 0;
        int newString = 0;

        while (oldOffset < code.length) {
            int opcode = BytecodeIo.u1(code, oldOffset);
            int oldLength = OpcodeTable.lengthAt(code, oldOffset);
            if (oldLength <= 0 || oldOffset + oldLength > code.length) {
                throw new IOException("invalid instruction length at offset " + oldOffset);
            }

            int newOpcode = opcode;
            int newLength = oldLength;
            int newCpIndex = -1;
            SwitchData switchData = null;

            if ((opcode == 0x12 || opcode == 0x13) && referencesString(code, oldOffset, opcode)) {
                int stringIndex = opcode == 0x12 ? BytecodeIo.u1(code, oldOffset + 1) : BytecodeIo.u2(code, oldOffset + 1);
                if (policy.needsRewrite(stringIndex)) {
                    int utf8Index = constantPool.addUtf8Copy(constantPool.string(stringIndex).stringIndex());
                    newCpIndex = constantPool.addString(utf8Index);
                    newUtf8++;
                    newString++;
                    rewritten++;
                    if (opcode == 0x12 && newCpIndex <= 255) {
                        newOpcode = 0x12;
                        newLength = 2;
                    } else {
                        newOpcode = 0x13;
                        newLength = 3;
                        if (opcode == 0x12) {
                            ldcToLdcW++;
                        }
                    }
                }
            } else if (opcode == 0xAA || opcode == 0xAB) {
                switchData = parseSwitch(code, oldOffset, opcode);
                newLength = 1 + BytecodeIo.switchPadding(newOffset) + switchData.payloadLength();
            }

            offsetMap.put(oldOffset, newOffset);
            instructions.add(new Instruction(oldOffset, opcode, oldLength, newOpcode, newLength, newCpIndex, switchData));
            oldOffset += oldLength;
            newOffset += newLength;
        }
        offsetMap.put(code.length, newOffset);
        return new ParsedCode(instructions, offsetMap, rewritten, ldcToLdcW, newUtf8, newString);
    }

    private boolean referencesString(byte[] code, int offset, int opcode) {
        int index = opcode == 0x12 ? BytecodeIo.u1(code, offset + 1) : BytecodeIo.u2(code, offset + 1);
        return constantPool.isString(index);
    }

    private SwitchData parseSwitch(byte[] code, int oldOffset, int opcode) throws IOException {
        int cursor = oldOffset + 1 + BytecodeIo.switchPadding(oldOffset);
        int defaultTarget = oldOffset + BytecodeIo.s4(code, cursor);
        cursor += 4;
        if (opcode == 0xAA) {
            int low = BytecodeIo.s4(code, cursor);
            int high = BytecodeIo.s4(code, cursor + 4);
            cursor += 8;
            int count = high - low + 1;
            if (count < 0) {
                throw new IOException("invalid tableswitch range at offset " + oldOffset);
            }
            int[] targets = new int[count];
            for (int i = 0; i < count; i++) {
                targets[i] = oldOffset + BytecodeIo.s4(code, cursor);
                cursor += 4;
            }
            return new SwitchData(true, defaultTarget, low, high, null, targets);
        }
        int pairs = BytecodeIo.s4(code, cursor);
        cursor += 4;
        if (pairs < 0) {
            throw new IOException("invalid lookupswitch pair count at offset " + oldOffset);
        }
        int[] matches = new int[pairs];
        int[] targets = new int[pairs];
        for (int i = 0; i < pairs; i++) {
            matches[i] = BytecodeIo.s4(code, cursor);
            targets[i] = oldOffset + BytecodeIo.s4(code, cursor + 4);
            cursor += 8;
        }
        return new SwitchData(false, defaultTarget, 0, 0, matches, targets);
    }

    private byte[] writeCode(byte[] oldCode, List<Instruction> instructions, OffsetMap offsetMap) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (Instruction instruction : instructions) {
            int expectedNewOffset = offsetMap.map(instruction.oldOffset());
            if (out.size() != expectedNewOffset) {
                throw new IOException("internal offset mismatch at " + instruction.oldOffset());
            }
            if (instruction.rewrittenLdc()) {
                BytecodeIo.writeU1(out, instruction.newOpcode());
                if (instruction.newOpcode() == 0x12) {
                    BytecodeIo.writeU1(out, instruction.newConstantPoolIndex());
                } else {
                    BytecodeIo.writeU2(out, instruction.newConstantPoolIndex());
                }
                continue;
            }
            if (instruction.isSwitch()) {
                writeSwitch(out, instruction, offsetMap);
                continue;
            }
            if (isShortBranch(instruction.opcode())) {
                writeShortBranch(oldCode, out, instruction, offsetMap);
                continue;
            }
            if (instruction.opcode() == 0xC8 || instruction.opcode() == 0xC9) {
                writeWideBranch(oldCode, out, instruction, offsetMap);
                continue;
            }
            out.write(oldCode, instruction.oldOffset(), instruction.oldLength());
        }
        return out.toByteArray();
    }

    private void writeSwitch(ByteArrayOutputStream out, Instruction instruction, OffsetMap offsetMap) throws IOException {
        SwitchData switchData = instruction.switchData();
        int newOffset = out.size();
        BytecodeIo.writeU1(out, instruction.opcode());
        for (int i = 0; i < BytecodeIo.switchPadding(newOffset); i++) {
            BytecodeIo.writeU1(out, 0);
        }
        BytecodeIo.writeS4(out, offsetMap.map(switchData.defaultTarget()) - newOffset);
        if (switchData.table()) {
            BytecodeIo.writeS4(out, switchData.low());
            BytecodeIo.writeS4(out, switchData.high());
            for (int target : switchData.targets()) {
                BytecodeIo.writeS4(out, offsetMap.map(target) - newOffset);
            }
        } else {
            BytecodeIo.writeS4(out, switchData.targets().length);
            for (int i = 0; i < switchData.targets().length; i++) {
                BytecodeIo.writeS4(out, switchData.matches()[i]);
                BytecodeIo.writeS4(out, offsetMap.map(switchData.targets()[i]) - newOffset);
            }
        }
    }

    private void writeShortBranch(byte[] oldCode, ByteArrayOutputStream out, Instruction instruction, OffsetMap offsetMap) throws IOException {
        int newOffset = out.size();
        int oldTarget = instruction.oldOffset() + BytecodeIo.s2(oldCode, instruction.oldOffset() + 1);
        int newTarget = offsetMap.map(oldTarget);
        BytecodeIo.writeU1(out, instruction.opcode());
        BytecodeIo.writeS2(out, newTarget - newOffset);
    }

    private void writeWideBranch(byte[] oldCode, ByteArrayOutputStream out, Instruction instruction, OffsetMap offsetMap) throws IOException {
        int newOffset = out.size();
        int oldTarget = instruction.oldOffset() + BytecodeIo.s4(oldCode, instruction.oldOffset() + 1);
        int newTarget = offsetMap.map(oldTarget);
        BytecodeIo.writeU1(out, instruction.opcode());
        BytecodeIo.writeS4(out, newTarget - newOffset);
    }

    private byte[] rewriteExceptionTable(ClassReader reader, OffsetMap offsetMap) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int count = reader.readU2();
        ClassIo.writeU2(out, count);
        for (int i = 0; i < count; i++) {
            ClassIo.writeU2(out, offsetMap.map(reader.readU2()));
            ClassIo.writeU2(out, offsetMap.map(reader.readU2()));
            ClassIo.writeU2(out, offsetMap.map(reader.readU2()));
            ClassIo.writeU2(out, reader.readU2());
        }
        return out.toByteArray();
    }

    private byte[] rewriteNestedAttributes(ClassReader reader, OffsetMap offsetMap, int oldCodeLength, int newCodeLength) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int count = reader.readU2();
        ClassIo.writeU2(out, count);
        for (int i = 0; i < count; i++) {
            int nameIndex = reader.readU2();
            int length = reader.readU4();
            byte[] bytes = reader.readBytes(length);
            String name = constantPool.utf8(nameIndex).displayText();
            byte[] rewritten = switch (name) {
                case "LineNumberTable" -> rewriteLineNumberTable(bytes, offsetMap);
                case "LocalVariableTable", "LocalVariableTypeTable" -> rewriteLocalVariableTable(bytes, offsetMap);
                case "StackMapTable" -> new StackMapTableRewriter(offsetMap).rewrite(bytes);
                case "RuntimeVisibleTypeAnnotations", "RuntimeInvisibleTypeAnnotations" ->
                        throw new IOException("unsupported Code offset-bearing attribute: " + name);
                default -> bytes;
            };
            ClassIo.writeU2(out, nameIndex);
            ClassIo.writeU4(out, rewritten.length);
            out.write(rewritten);
        }
        if (reader.hasRemaining()) {
            throw new IOException("trailing bytes in Code attribute: " + reader.remaining());
        }
        return out.toByteArray();
    }

    private byte[] rewriteLineNumberTable(byte[] bytes, OffsetMap offsetMap) throws IOException {
        ClassReader reader = new ClassReader(bytes);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int count = reader.readU2();
        ClassIo.writeU2(out, count);
        for (int i = 0; i < count; i++) {
            ClassIo.writeU2(out, offsetMap.map(reader.readU2()));
            ClassIo.writeU2(out, reader.readU2());
        }
        return out.toByteArray();
    }

    private byte[] rewriteLocalVariableTable(byte[] bytes, OffsetMap offsetMap) throws IOException {
        ClassReader reader = new ClassReader(bytes);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int count = reader.readU2();
        ClassIo.writeU2(out, count);
        for (int i = 0; i < count; i++) {
            int oldStart = reader.readU2();
            int oldLength = reader.readU2();
            int newStart = offsetMap.map(oldStart);
            int newEnd = offsetMap.map(oldStart + oldLength);
            ClassIo.writeU2(out, newStart);
            ClassIo.writeU2(out, newEnd - newStart);
            out.write(reader.readBytes(6));
        }
        return out.toByteArray();
    }

    private boolean isShortBranch(int opcode) {
        return (opcode >= 0x99 && opcode <= 0xA8) || opcode == 0xC6 || opcode == 0xC7;
    }

    private record ParsedCode(
            List<Instruction> instructions,
            OffsetMap offsetMap,
            int ldcSitesRewritten,
            int ldcToLdcWConversions,
            int newUtf8Constants,
            int newStringConstants
    ) {
    }
}
