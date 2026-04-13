package net.jnxyp.jarstringdecoupler.cli;

public enum Mode {
    SCAN("scan"),
    STRING_CONSTANTS("string-constants"),
    LDC_SITES("ldc-sites");

    private final String cliName;

    Mode(String cliName) {
        this.cliName = cliName;
    }

    public String cliName() {
        return cliName;
    }

    public static Mode fromCliName(String value) {
        for (Mode mode : values()) {
            if (mode.cliName.equals(value)) {
                return mode;
            }
        }
        throw new IllegalArgumentException("unknown mode: " + value);
    }
}
