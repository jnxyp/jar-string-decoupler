package net.jnxyp.jarstringdecoupler.code;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

final class OffsetMap {
    private final Map<Integer, Integer> oldToNew = new HashMap<>();

    void put(int oldOffset, int newOffset) {
        oldToNew.put(oldOffset, newOffset);
    }

    int map(int oldOffset) throws IOException {
        Integer mapped = oldToNew.get(oldOffset);
        if (mapped == null) {
            throw new IOException("no rewritten offset for bytecode offset " + oldOffset);
        }
        return mapped;
    }
}
