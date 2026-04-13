package net.jnxyp.jarstringdecoupler.code;

record SwitchData(
        boolean table,
        int defaultTarget,
        int low,
        int high,
        int[] matches,
        int[] targets
) {
    int payloadLength() {
        return table ? 12 + targets.length * 4 : 8 + targets.length * 8;
    }
}
