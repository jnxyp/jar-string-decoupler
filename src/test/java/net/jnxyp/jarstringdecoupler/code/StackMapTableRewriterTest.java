package net.jnxyp.jarstringdecoupler.code;

import org.junit.jupiter.api.Test;
import java.io.IOException;
import static org.junit.jupiter.api.Assertions.*;

class StackMapTableRewriterTest {
    private final OffsetMap offsets = new OffsetMap();

    @Test
    void remapsUninitializedInFullFrameLocalsAndStackButKeepsObjectPoolIndex() throws Exception {
        offsets.put(6, 8); offsets.put(20, 24);
        assertArrayEquals(bytes(0,1,255,0,24,0,2,8,0,8,7,0,6,0,1,8,0,8),
                rewrite(0,1,255,0,20,0,2,8,0,6,7,0,6,0,1,8,0,6));
    }

    @Test
    void convertsCompactFramesAt63BoundaryAndRemapsAppendTypes() throws Exception {
        offsets.put(6, 8); offsets.put(63, 64); offsets.put(64, 65);
        assertArrayEquals(bytes(0,1,251,0,64), rewrite(0,1,63));
        assertArrayEquals(bytes(0,1,247,0,64,8,0,8), rewrite(0,1,127,8,0,6));
        assertArrayEquals(bytes(0,2,251,0,64,252,0,0,8,0,8), rewrite(0,2,63,252,0,0,8,0,6));
    }

    @Test
    void rejectsUnknownUninitializedOffset() {
        offsets.put(20, 24);
        assertThrows(IOException.class, () -> rewrite(0,1,84,8,0,6));
    }

    @Test
    void rejectsKnownOffsetsThatDoNotPointToNewInstructions() {
        offsets.put(20, 24); offsets.put(5, 8); offsets.put(6, 9);
        assertThrows(IOException.class, () -> rewrite(0,1,84,8,0,5));
        assertThrows(IOException.class, () -> rewrite(0,1,84,8,0,6));
    }

    @Test
    void rejectsOpcodeByteInsideOperandAndEndOfCode() {
        offsets.put(20, 24); offsets.put(7, 8); offsets.put(70, 8);
        assertThrows(IOException.class, () -> rewrite(0,1,84,8,0,7));
        assertThrows(IOException.class, () -> rewrite(0,1,84,8,0,70));
    }

    private byte[] rewrite(int... values) throws IOException {
        byte[] oldCode = new byte[70], newCode = new byte[72];
        oldCode[6] = (byte) 0xBB; oldCode[7] = (byte) 0xBB;
        newCode[8] = (byte) 0xBB;
        return new StackMapTableRewriter(offsets, oldCode, newCode).rewrite(bytes(values));
    }

    private static byte[] bytes(int... values) {
        byte[] bytes = new byte[values.length];
        for (int i = 0; i < values.length; i++) bytes[i] = (byte) values[i];
        return bytes;
    }
}
