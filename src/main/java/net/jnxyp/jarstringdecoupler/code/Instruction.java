package net.jnxyp.jarstringdecoupler.code;

record Instruction(
        int oldOffset,
        int opcode,
        int oldLength,
        int newOpcode,
        int newLength,
        int newConstantPoolIndex,
        SwitchData switchData
) {
    boolean rewrittenLdc() {
        return newConstantPoolIndex > 0;
    }

    boolean isSwitch() {
        return switchData != null;
    }
}
