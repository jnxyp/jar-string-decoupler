package net.jnxyp.jarstringdecoupler.constantpool;

import java.io.IOException;
import java.io.OutputStream;

public interface CpInfo {
    int tag();

    void write(OutputStream out) throws IOException;

    default int[] utf8References() {
        return new int[0];
    }
}
