package net.jnxyp.jarstringdecoupler.code;

public final class OpcodeTable {
    private static final int[] LENGTHS = new int[256];

    static {
        for (int i = 0; i < LENGTHS.length; i++) {
            LENGTHS[i] = 1;
        }
        set(0x10, 2);
        set(0x11, 3);
        set(0x12, 2);
        set(0x13, 3);
        set(0x14, 3);
        for (int op = 0x15; op <= 0x19; op++) set(op, 2);
        for (int op = 0x36; op <= 0x3A; op++) set(op, 2);
        set(0x84, 3);
        for (int op = 0x99; op <= 0xA8; op++) set(op, 3);
        set(0xA9, 2);
        set(0xAA, -1);
        set(0xAB, -1);
        set(0xB2, 3);
        set(0xB3, 3);
        set(0xB4, 3);
        set(0xB5, 3);
        set(0xB6, 3);
        set(0xB7, 3);
        set(0xB8, 3);
        set(0xB9, 5);
        set(0xBA, 5);
        set(0xBB, 3);
        set(0xBC, 2);
        set(0xBD, 3);
        set(0xC0, 3);
        set(0xC1, 3);
        set(0xC4, -1);
        set(0xC5, 4);
        set(0xC6, 3);
        set(0xC7, 3);
        set(0xC8, 5);
        set(0xC9, 5);
    }

    private OpcodeTable() {
    }

    public static int lengthAt(byte[] code, int offset) {
        int opcode = code[offset] & 0xFF;
        if (opcode == 0xAA) {
            int cursor = offset + 1 + padding(offset);
            if (cursor + 12 > code.length) {
                return code.length - offset;
            }
            int low = s4(code, cursor + 4);
            int high = s4(code, cursor + 8);
            long entries = (long) high - low + 1L;
            if (entries < 0 || entries > Integer.MAX_VALUE / 4L) {
                return code.length - offset;
            }
            return 1 + padding(offset) + 12 + (int) entries * 4;
        }
        if (opcode == 0xAB) {
            int cursor = offset + 1 + padding(offset);
            if (cursor + 8 > code.length) {
                return code.length - offset;
            }
            int pairs = s4(code, cursor + 4);
            if (pairs < 0 || pairs > Integer.MAX_VALUE / 8) {
                return code.length - offset;
            }
            return 1 + padding(offset) + 8 + pairs * 8;
        }
        if (opcode == 0xC4) {
            if (offset + 2 > code.length) {
                return code.length - offset;
            }
            int widened = code[offset + 1] & 0xFF;
            return widened == 0x84 ? 6 : 4;
        }
        return LENGTHS[opcode];
    }

    private static void set(int opcode, int length) {
        LENGTHS[opcode] = length;
    }

    private static int padding(int opcodeOffset) {
        return (4 - ((opcodeOffset + 1) & 3)) & 3;
    }

    private static int s4(byte[] bytes, int offset) {
        return ((bytes[offset] & 0xFF) << 24)
                | ((bytes[offset + 1] & 0xFF) << 16)
                | ((bytes[offset + 2] & 0xFF) << 8)
                | (bytes[offset + 3] & 0xFF);
    }
}
