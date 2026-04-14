package net.jnxyp.jarstringdecoupler.jar;

import net.jnxyp.jarstringdecoupler.classfile.ClassFile;
import net.jnxyp.jarstringdecoupler.classfile.ClassBodyLdcSitesDecoupler;
import net.jnxyp.jarstringdecoupler.classfile.ClassFileParser;
import net.jnxyp.jarstringdecoupler.classfile.StringConstantsDecoupler;
import net.jnxyp.jarstringdecoupler.cli.Mode;
import net.jnxyp.jarstringdecoupler.cli.Options;
import net.jnxyp.jarstringdecoupler.report.ClassReport;
import net.jnxyp.jarstringdecoupler.report.RewriteReport;
import net.jnxyp.jarstringdecoupler.verify.AsmVerifier;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;

public final class JarProcessor {
    private static final long REPRODUCIBLE_TIME = 0L;

    public RewriteReport process(Options options) throws IOException {
        RewriteReport report = new RewriteReport(options);
        if (options.input() != null) {
            processOne(options.input(), options.output(), options, report);
        } else {
            processDirectory(options, report);
        }
        return report;
    }

    private void processDirectory(Options options, RewriteReport report) throws IOException {
        PathMatcher include = FileSystems.getDefault().getPathMatcher("glob:" + options.include());
        PathMatcher exclude = options.exclude() == null ? null : FileSystems.getDefault().getPathMatcher("glob:" + options.exclude());
        List<Path> inputs;
        try (var stream = Files.list(options.inputDir())) {
            inputs = stream
                    .filter(Files::isRegularFile)
                    .filter(path -> include.matches(path.getFileName()))
                    .filter(path -> exclude == null || !exclude.matches(path.getFileName()))
                    .sorted()
                    .toList();
        }
        if (options.outputDir() != null && !options.dryRun() && options.mode() != Mode.SCAN) {
            Files.createDirectories(options.outputDir());
        }
        for (Path input : inputs) {
            Path output = options.outputDir() == null ? null : options.outputDir().resolve(defaultOutputFileName(input));
            processOne(input, output, options, report);
        }
    }

    private void processOne(Path input, Path output, Options options, RewriteReport report) throws IOException {
        if (output == null && options.mode() != Mode.SCAN && !options.dryRun()) {
            output = defaultOutputPath(input);
        }
        report.setInput(input);
        if (output != null) {
            report.setOutput(output);
        }
        if (options.mode() != Mode.SCAN && !options.dryRun()) {
            Path parent = output.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
        }

        List<JarEntryData> entries = readEntries(input, options.reproducible());
        boolean signed = entries.stream().anyMatch(entry -> isSignatureFile(entry.name()));
        if (signed) {
            report.addWarning("signed JAR detected; modifying classes will invalidate signatures");
        }

        List<JarEntryData> outputEntries = new ArrayList<>();
        for (JarEntryData entry : entries) {
            if (options.stripSignatures() && isSignatureFile(entry.name())) {
                report.addWarning("stripped signature entry: " + entry.name());
                continue;
            }
            if (entry.name().endsWith(".class") && !entry.directory()) {
                outputEntries.add(processClassEntry(entry, options, report));
            } else {
                outputEntries.add(entry);
            }
        }

        if (options.mode() != Mode.SCAN && !options.dryRun()) {
            writeEntries(output, outputEntries, options.reproducible());
        }
    }

    private JarEntryData processClassEntry(JarEntryData entry, Options options, RewriteReport report) throws IOException {
        report.incrementClassesProcessed();
        try {
            ClassFile classFile = new ClassFileParser().parse(entry.bytes());
            ClassReport classReport = classFile.analyze(entry.name());
            if (options.mode() == Mode.STRING_CONSTANTS) {
                new StringConstantsDecoupler().decouple(classFile, classReport, options.failOnConstantPoolOverflow());
            } else if (options.mode() == Mode.LDC_SITES) {
                classFile = new ClassBodyLdcSitesDecoupler().decouple(classFile, classReport);
            }
            report.addClass(classReport);
            if ((options.mode() == Mode.STRING_CONSTANTS || options.mode() == Mode.LDC_SITES)
                    && classReport.modified() && !options.dryRun()) {
                byte[] rewrittenBytes = classFile.toBytes();
                if (options.verify()) {
                    new AsmVerifier().verify(rewrittenBytes, entry.name());
                }
                report.incrementClassesModified();
                return entry.withBytes(rewrittenBytes, ZipEntry.DEFLATED);
            }
            if (options.verify()) {
                new AsmVerifier().verify(classFile.toBytes(), entry.name());
            }
            if (classReport.modified()) {
                report.incrementClassesModified();
            }
            return entry;
        } catch (Exception e) {
            if (shouldFail(e, options)) {
                if (e instanceof IOException ioException) {
                    throw ioException;
                }
                throw new IOException(e.getMessage(), e);
            }
            ClassReport failed = ClassReport.failed(entry.name(), e.getMessage());
            report.addClass(failed);
            report.addWarning("failed to process " + entry.name() + ": " + e.getMessage());
            return entry;
        }
    }

    private boolean shouldFail(Exception e, Options options) {
        String message = e.getMessage() == null ? "" : e.getMessage();
        return options.verify()
                || (options.failOnConstantPoolOverflow() && message.contains("constant pool overflow"))
                || (options.failOnUnsupportedAttribute() && message.contains("unsupported"));
    }

    private List<JarEntryData> readEntries(Path input, boolean reproducible) throws IOException {
        List<JarEntryData> entries = new ArrayList<>();
        try (JarFile jarFile = new JarFile(input.toFile(), false)) {
            Enumeration<JarEntry> enumeration = jarFile.entries();
            while (enumeration.hasMoreElements()) {
                JarEntry entry = enumeration.nextElement();
                byte[] bytes;
                if (entry.isDirectory()) {
                    bytes = new byte[0];
                } else {
                    try (InputStream in = jarFile.getInputStream(entry)) {
                        bytes = readAll(in);
                    }
                }
                entries.add(JarEntryData.from(entry, bytes));
            }
        }
        if (reproducible) {
            entries.sort(Comparator.comparing(JarEntryData::name));
        }
        return entries;
    }

    private void writeEntries(Path output, List<JarEntryData> entries, boolean reproducible) throws IOException {
        try (JarOutputStream jarOut = new JarOutputStream(Files.newOutputStream(output))) {
            for (JarEntryData data : entries) {
                JarEntry entry = new JarEntry(data.name());
                entry.setTime(reproducible ? REPRODUCIBLE_TIME : data.time());
                if (data.directory()) {
                    jarOut.putNextEntry(entry);
                    jarOut.closeEntry();
                    continue;
                }
                if (data.method() == ZipEntry.STORED) {
                    entry.setMethod(ZipEntry.STORED);
                    entry.setSize(data.bytes().length);
                    entry.setCompressedSize(data.bytes().length);
                    CRC32 crc32 = new CRC32();
                    crc32.update(data.bytes());
                    entry.setCrc(crc32.getValue());
                } else {
                    entry.setMethod(ZipEntry.DEFLATED);
                }
                jarOut.putNextEntry(entry);
                jarOut.write(data.bytes());
                jarOut.closeEntry();
            }
        }
    }

    private boolean isSignatureFile(String name) {
        String upper = name.toUpperCase(Locale.ROOT);
        return upper.startsWith("META-INF/")
                && (upper.endsWith(".SF") || upper.endsWith(".RSA") || upper.endsWith(".DSA") || upper.endsWith(".EC"));
    }

    private Path defaultOutputPath(Path input) {
        Path fileName = defaultOutputFileName(input);
        Path parent = input.toAbsolutePath().getParent();
        return parent == null ? fileName : parent.resolve(fileName);
    }

    private Path defaultOutputFileName(Path input) {
        String fileName = input.getFileName().toString();
        String outputName;
        if (fileName.toLowerCase(Locale.ROOT).endsWith(".jar")) {
            outputName = fileName.substring(0, fileName.length() - 4) + "_decoupled.jar";
        } else {
            outputName = fileName + "_decoupled.jar";
        }
        return Path.of(outputName);
    }

    private static byte[] readAll(InputStream input) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        input.transferTo(out);
        return out.toByteArray();
    }
}
