package net.jnxyp.jarstringdecoupler.cli;

import java.io.PrintStream;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public record Options(
        Mode mode,
        Path input,
        Path output,
        Path inputDir,
        Path outputDir,
        String include,
        String exclude,
        Path report,
        boolean dryRun,
        boolean verify,
        boolean reproducible,
        boolean failOnConstantPoolOverflow,
        boolean failOnUnsupportedAttribute,
        boolean stripSignatures,
        boolean quiet,
        boolean verbose,
        boolean help
) {
    public static Options parse(String[] args) {
        Map<String, String> values = new HashMap<>();
        Map<String, Boolean> flags = new HashMap<>();
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            if (!arg.startsWith("--")) {
                throw new IllegalArgumentException("unexpected argument: " + arg);
            }
            String name = arg.substring(2);
            if (isFlag(name)) {
                if (i + 1 < args.length && isBooleanLiteral(args[i + 1])) {
                    flags.put(name, Boolean.parseBoolean(args[++i]));
                } else {
                    flags.put(name, true);
                }
                continue;
            }
            if (i + 1 >= args.length || args[i + 1].startsWith("--")) {
                throw new IllegalArgumentException("missing value for --" + name);
            }
            values.put(name, args[++i]);
        }

        boolean help = flags.getOrDefault("help", false);
        Mode mode = Mode.fromCliName(values.getOrDefault("mode", "ldc-sites"));
        Options options = new Options(
                mode,
                path(values.get("input")),
                path(values.get("output")),
                path(values.get("input-dir")),
                path(values.get("output-dir")),
                values.getOrDefault("include", "*.jar"),
                values.get("exclude"),
                path(values.get("report")),
                flags.getOrDefault("dry-run", false),
                flags.getOrDefault("verify", true),
                flags.getOrDefault("reproducible", false),
                flags.getOrDefault("fail-on-constant-pool-overflow", true),
                flags.getOrDefault("fail-on-unsupported-attribute", true),
                flags.getOrDefault("strip-signatures", false),
                flags.getOrDefault("quiet", false),
                flags.getOrDefault("verbose", false),
                help
        );
        if (!help) {
            options.validate();
        }
        return options;
    }

    private void validate() {
        boolean single = input != null;
        boolean batch = inputDir != null;
        if (single == batch) {
            throw new IllegalArgumentException("provide exactly one of --input or --input-dir");
        }
        if (mode != Mode.SCAN && !dryRun) {
            if (single && output == null) {
                throw new IllegalArgumentException("--output is required unless --mode scan or --dry-run is used");
            }
            if (batch && outputDir == null) {
                throw new IllegalArgumentException("--output-dir is required unless --mode scan or --dry-run is used");
            }
        }
    }

    private static boolean isFlag(String name) {
        return switch (name) {
            case "help", "dry-run", "verify", "reproducible", "fail-on-constant-pool-overflow",
                    "fail-on-unsupported-attribute", "strip-signatures", "quiet", "verbose" -> true;
            default -> false;
        };
    }

    private static boolean isBooleanLiteral(String value) {
        return "true".equalsIgnoreCase(value) || "false".equalsIgnoreCase(value);
    }

    private static Path path(String value) {
        return value == null ? null : Path.of(value);
    }

    public static void printUsage(PrintStream out) {
        out.println("Usage:");
        out.println("  java -jar jar-string-decoupler.jar --input in.jar --output out.jar --mode scan|string-constants|ldc-sites");
        out.println("  java -jar jar-string-decoupler.jar --input-dir jars-in --output-dir jars-out --mode scan|string-constants");
        out.println();
        out.println("Options:");
        out.println("  --mode <scan|string-constants|ldc-sites>   Rewrite mode (default: ldc-sites)");
        out.println("  --input <path>                             Single JAR input (default: none)");
        out.println("  --output <path>                            Single JAR output (default: none)");
        out.println("  --input-dir <path>                         Batch input directory (default: none)");
        out.println("  --output-dir <path>                        Batch output directory (default: none)");
        out.println("  --include <glob>                           Batch include glob (default: *.jar)");
        out.println("  --exclude <glob>                           Batch exclude glob (default: none)");
        out.println("  --report <path>                            Write JSON report (default: none)");
        out.println("  --dry-run [true|false]                     Analyze without writing output (default: false)");
        out.println("  --verify [true|false]                      Parse rewritten classes with ASM (default: true)");
        out.println("  --reproducible [true|false]                Stable timestamps and entry order (default: false)");
        out.println("  --fail-on-constant-pool-overflow [true|false]");
        out.println("                                             Fail instead of skipping overflow classes (default: true)");
        out.println("  --fail-on-unsupported-attribute [true|false]");
        out.println("                                             Fail instead of skipping unsupported classes (default: true)");
        out.println("  --strip-signatures [true|false]            Remove META-INF signature files (default: false)");
        out.println("  --quiet [true|false]                       Suppress summary output (default: false)");
        out.println("  --verbose [true|false]                     Include class warnings in console failures (default: false)");
        out.println("  --help [true|false]                        Print this help (default: false)");
    }
}
