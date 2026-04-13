package dev.jarstringdecoupler.report;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class ClassReport {
    private final String path;
    private final int majorVersion;
    private final int constantPoolCountBefore;
    private int constantPoolCountAfter;
    private boolean modified;
    private int stringLdcSites;
    private int sharedStringConstants;
    private int utf8SharedByStrings;
    private int utf8SharedWithMetadata;
    private int ldcUtf8SharedByStrings;
    private int ldcUtf8SharedWithMetadata;
    private int newUtf8Constants;
    private int newStringConstants;
    private int ldcSitesRewritten;
    private int ldcToLdcWConversions;
    private final List<String> warnings = new ArrayList<>();

    public ClassReport(String path, int majorVersion, int constantPoolCountBefore, int constantPoolCountAfter) {
        this.path = path;
        this.majorVersion = majorVersion;
        this.constantPoolCountBefore = constantPoolCountBefore;
        this.constantPoolCountAfter = constantPoolCountAfter;
    }

    public static ClassReport failed(String path, String warning) {
        ClassReport report = new ClassReport(path, -1, 0, 0);
        report.addWarning(warning);
        return report;
    }

    public String path() {
        return path;
    }

    public int majorVersion() {
        return majorVersion;
    }

    public int constantPoolCountBefore() {
        return constantPoolCountBefore;
    }

    public int constantPoolCountAfter() {
        return constantPoolCountAfter;
    }

    public void setConstantPoolCountAfter(int constantPoolCountAfter) {
        this.constantPoolCountAfter = constantPoolCountAfter;
    }

    public boolean modified() {
        return modified;
    }

    public void setModified(boolean modified) {
        this.modified = modified;
    }

    public int stringLdcSites() {
        return stringLdcSites;
    }

    public int sharedStringConstants() {
        return sharedStringConstants;
    }

    public int utf8SharedByStrings() {
        return utf8SharedByStrings;
    }

    public int utf8SharedWithMetadata() {
        return utf8SharedWithMetadata;
    }

    public int ldcUtf8SharedByStrings() {
        return ldcUtf8SharedByStrings;
    }

    public int ldcUtf8SharedWithMetadata() {
        return ldcUtf8SharedWithMetadata;
    }

    public int newUtf8Constants() {
        return newUtf8Constants;
    }

    public int newStringConstants() {
        return newStringConstants;
    }

    public int ldcSitesRewritten() {
        return ldcSitesRewritten;
    }

    public int ldcToLdcWConversions() {
        return ldcToLdcWConversions;
    }

    public List<String> warnings() {
        return Collections.unmodifiableList(warnings);
    }

    public void incrementStringLdcSites() {
        stringLdcSites++;
    }

    public void incrementSharedStringConstants() {
        sharedStringConstants++;
    }

    public void incrementUtf8SharedByStrings() {
        utf8SharedByStrings++;
    }

    public void incrementUtf8SharedWithMetadata() {
        utf8SharedWithMetadata++;
    }

    public void incrementLdcUtf8SharedByStrings() {
        ldcUtf8SharedByStrings++;
    }

    public void incrementLdcUtf8SharedWithMetadata() {
        ldcUtf8SharedWithMetadata++;
    }

    public void incrementNewUtf8Constants() {
        newUtf8Constants++;
    }

    public void incrementNewStringConstants() {
        newStringConstants++;
    }

    public void addNewStringConstants(int count) {
        newStringConstants += count;
    }

    public void addNewUtf8Constants(int count) {
        newUtf8Constants += count;
    }

    public void addLdcSitesRewritten(int count) {
        ldcSitesRewritten += count;
    }

    public void addLdcToLdcWConversions(int count) {
        ldcToLdcWConversions += count;
    }

    public void addWarning(String warning) {
        warnings.add(warning);
    }
}
