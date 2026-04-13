package net.jnxyp.jarstringdecoupler.code;

public record CodeRewriteResult(byte[] bytes, int ldcSitesRewritten, int ldcToLdcWConversions, int newUtf8Constants, int newStringConstants) {
    public boolean modified() {
        return ldcSitesRewritten > 0;
    }
}
