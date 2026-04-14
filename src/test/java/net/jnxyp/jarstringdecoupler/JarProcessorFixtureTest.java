package net.jnxyp.jarstringdecoupler;

import net.jnxyp.jarstringdecoupler.cli.Options;
import net.jnxyp.jarstringdecoupler.jar.JarProcessor;
import net.jnxyp.jarstringdecoupler.report.ClassReport;
import net.jnxyp.jarstringdecoupler.report.RewriteReport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JarProcessorFixtureTest {
    private static final Path FIXTURE_DIR = Path.of("test-fixtures", "jars");
    private static final Path API_JAR = FIXTURE_DIR.resolve("sample1.jar");
    private static final Path OBF_JAR = FIXTURE_DIR.resolve("sample2.jar");

    @TempDir
    Path tempDir;

    @Test
    void scanHandlesRealFixtureJars() throws IOException {
        requireFixtures();

        RewriteReport apiReport = process("--input", API_JAR.toString(), "--mode", "scan");
        RewriteReport obfReport = process("--input", OBF_JAR.toString(), "--mode", "scan");

        assertEquals(3450, apiReport.classesProcessed());
        assertEquals(2818, obfReport.classesProcessed());
        assertEquals(28754, apiReport.stringLdcSites());
        assertEquals(20590, obfReport.stringLdcSites());
        assertTrue(apiReport.warnings().isEmpty(), apiReport.warnings().toString());
        assertTrue(obfReport.warnings().isEmpty(), obfReport.warnings().toString());
    }

    @Test
    void stringConstantsModeDecouplesUtf8LayerForRealFixtureJars() throws IOException {
        requireFixtures();

        Path apiOutput = tempDir.resolve("sample1.string-constants.jar");
        Path obfOutput = tempDir.resolve("sample2.string-constants.jar");

        RewriteReport apiRewrite = process("--input", API_JAR.toString(), "--output", apiOutput.toString(),
                "--mode", "string-constants");
        RewriteReport obfRewrite = process("--input", OBF_JAR.toString(), "--output", obfOutput.toString(),
                "--mode", "string-constants");

        assertTrue(Files.size(apiOutput) > 0);
        assertTrue(Files.size(obfOutput) > 0);
        assertEquals(380, apiRewrite.classesModified());
        assertEquals(56, obfRewrite.classesModified());
        assertEquals(2062, apiRewrite.newUtf8Constants());
        assertEquals(270, obfRewrite.newUtf8Constants());
        assertTrue(apiRewrite.newUtf8Constants() < 23254);
        assertTrue(obfRewrite.newUtf8Constants() < 14889);
        assertTrue(apiRewrite.warnings().isEmpty(), apiRewrite.warnings().toString());
        assertTrue(obfRewrite.warnings().isEmpty(), obfRewrite.warnings().toString());

        RewriteReport apiScan = process("--input", apiOutput.toString(), "--mode", "scan");
        RewriteReport obfScan = process("--input", obfOutput.toString(), "--mode", "scan");

        assertNoUtf8Sharing(apiScan);
        assertNoUtf8Sharing(obfScan);
    }

    @Test
    void ldcSitesModeDecouplesLoadedStringSitesForRealFixtureJars() throws IOException {
        requireFixtures();

        Path apiOutput = tempDir.resolve("sample1.ldc-sites.jar");
        Path obfOutput = tempDir.resolve("sample2.ldc-sites.jar");

        RewriteReport apiRewrite = process("--input", API_JAR.toString(), "--output", apiOutput.toString(),
                "--mode", "ldc-sites", "--verify");
        RewriteReport obfRewrite = process("--input", OBF_JAR.toString(), "--output", obfOutput.toString(),
                "--mode", "ldc-sites", "--verify");

        assertTrue(Files.size(apiOutput) > 0);
        assertTrue(Files.size(obfOutput) > 0);
        assertEquals(1056, apiRewrite.classesModified());
        assertEquals(572, obfRewrite.classesModified());
        assertEquals(12481, apiRewrite.ldcSitesRewritten());
        assertEquals(8563, obfRewrite.ldcSitesRewritten());
        assertEquals(apiRewrite.ldcSitesRewritten(), apiRewrite.newStringConstants());
        assertEquals(obfRewrite.ldcSitesRewritten(), obfRewrite.newStringConstants());
        assertTrue(apiRewrite.warnings().isEmpty(), apiRewrite.warnings().toString());
        assertTrue(obfRewrite.warnings().isEmpty(), obfRewrite.warnings().toString());

        RewriteReport apiScan = process("--input", apiOutput.toString(), "--mode", "scan", "--verify");
        RewriteReport obfScan = process("--input", obfOutput.toString(), "--mode", "scan", "--verify");

        assertNoLoadedStringSharing(apiScan);
        assertNoLoadedStringSharing(obfScan);
    }

    @Test
    void missingOutputDefaultsToDecoupledJarNextToInput() throws IOException {
        requireFixtures();

        Path input = tempDir.resolve("sample2.jar");
        Files.copy(OBF_JAR, input);
        Path defaultOutput = tempDir.resolve("sample2_decoupled.jar");

        RewriteReport report = process("--input", input.toString(), "--verify", "false");

        assertTrue(Files.size(defaultOutput) > 0);
        assertEquals(defaultOutput, report.output());
        assertEquals(572, report.classesModified());
    }

    private RewriteReport process(String... args) throws IOException {
        return new JarProcessor().process(Options.parse(args));
    }

    private void assertNoUtf8Sharing(RewriteReport report) {
        assertFalse(report.classes().isEmpty());
        for (ClassReport classReport : report.classes()) {
            assertEquals(0, classReport.utf8SharedByStrings(), classReport.path());
            assertEquals(0, classReport.utf8SharedWithMetadata(), classReport.path());
        }
    }

    private void assertNoLoadedStringSharing(RewriteReport report) {
        assertFalse(report.classes().isEmpty());
        for (ClassReport classReport : report.classes()) {
            assertEquals(0, classReport.sharedStringConstants(), classReport.path());
            assertEquals(0, classReport.ldcUtf8SharedByStrings(), classReport.path());
            assertEquals(0, classReport.ldcUtf8SharedWithMetadata(), classReport.path());
        }
    }

    private void requireFixtures() {
        assertTrue(Files.isRegularFile(API_JAR), "missing fixture: " + API_JAR);
        assertTrue(Files.isRegularFile(OBF_JAR), "missing fixture: " + OBF_JAR);
    }
}
