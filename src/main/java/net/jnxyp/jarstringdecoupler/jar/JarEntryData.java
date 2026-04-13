package net.jnxyp.jarstringdecoupler.jar;

import java.util.Arrays;
import java.util.jar.JarEntry;

record JarEntryData(String name, boolean directory, long time, int method, byte[] bytes) {
    static JarEntryData from(JarEntry entry, byte[] bytes) {
        return new JarEntryData(entry.getName(), entry.isDirectory(), entry.getTime(), entry.getMethod(),
                Arrays.copyOf(bytes, bytes.length));
    }

    JarEntryData withBytes(byte[] newBytes, int newMethod) {
        return new JarEntryData(name, directory, time, newMethod, Arrays.copyOf(newBytes, newBytes.length));
    }

    @Override
    public byte[] bytes() {
        return Arrays.copyOf(bytes, bytes.length);
    }
}
