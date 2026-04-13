package net.jnxyp.jarstringdecoupler.report;

import net.jnxyp.jarstringdecoupler.cli.Options;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class RewriteReport {
    private final String mode;
    private Path input;
    private Path output;
    private int classesProcessed;
    private int classesModified;
    private final List<String> warnings = new ArrayList<>();
    private final List<ClassReport> classes = new ArrayList<>();

    public RewriteReport(Options options) {
        this.mode = options.mode().cliName();
        this.input = options.input() != null ? options.input() : options.inputDir();
        this.output = options.output() != null ? options.output() : options.outputDir();
    }

    public String mode() {
        return mode;
    }

    public Path input() {
        return input;
    }

    public void setInput(Path input) {
        if (this.input == null || !this.input.equals(input.getParent())) {
            this.input = input;
        }
    }

    public Path output() {
        return output;
    }

    public void setOutput(Path output) {
        if (this.output == null || !this.output.equals(output.getParent())) {
            this.output = output;
        }
    }

    public int classesProcessed() {
        return classesProcessed;
    }

    public int classesModified() {
        return classesModified;
    }

    public List<String> warnings() {
        return Collections.unmodifiableList(warnings);
    }

    public List<ClassReport> classes() {
        return Collections.unmodifiableList(classes);
    }

    public void incrementClassesProcessed() {
        classesProcessed++;
    }

    public void incrementClassesModified() {
        classesModified++;
    }

    public void addWarning(String warning) {
        warnings.add(warning);
    }

    public void addClass(ClassReport classReport) {
        classes.add(classReport);
    }

    public int stringLdcSites() {
        return classes.stream().mapToInt(ClassReport::stringLdcSites).sum();
    }

    public int newUtf8Constants() {
        return classes.stream().mapToInt(ClassReport::newUtf8Constants).sum();
    }

    public int newStringConstants() {
        return classes.stream().mapToInt(ClassReport::newStringConstants).sum();
    }

    public int ldcSitesRewritten() {
        return classes.stream().mapToInt(ClassReport::ldcSitesRewritten).sum();
    }

    public String shortSummary() {
        return "mode=" + mode
                + ", classesProcessed=" + classesProcessed
                + ", classesModified=" + classesModified
                + ", stringLdcSites=" + stringLdcSites()
                + ", ldcSitesRewritten=" + ldcSitesRewritten()
                + ", newUtf8Constants=" + newUtf8Constants()
                + ", warnings=" + warnings.size();
    }
}
