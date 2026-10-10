# jar-string-decoupler

> [!WARNING]
> This project was generated through LLM vibe coding. The code has not been rigorously reviewed. Please inspect and test it carefully before use.

中文文档：[README_CN.md](README_CN.md)

A Java 17+ command line tool that makes string literals in JAR files independently editable at each `ldc` / `ldc_w` usage site:

```text
each string load site -> unique CONSTANT_String -> unique CONSTANT_Utf8
```

This separates strings shared by several instructions or by metadata such as class names and descriptors. Already isolated sites stay unchanged. New constants are appended, preserving existing constant pool indices and class versions.

## Quick Start

Download a fat JAR from [Releases](https://github.com/jnxyp/jar-string-decoupler/releases), or build from source as described below. Save it as `jar-string-decoupler.jar`.

The examples below decouple a JAR with the default output path, choose an output path and JSON report, and scan the result without rewriting it:

```bash
java "-Dfile.encoding=UTF-8" -jar jar-string-decoupler.jar --input input.jar
java "-Dfile.encoding=UTF-8" -jar jar-string-decoupler.jar --input input.jar --output output.jar --report report.json
java "-Dfile.encoding=UTF-8" -jar jar-string-decoupler.jar --input output.jar --mode scan --report scan-after.json
```

Without `--output`, `input.jar` produces `input_decoupled.jar`. After full decoupling, `sharedStringConstants`, `ldcUtf8SharedByStrings`, and `ldcUtf8SharedWithMetadata` should be `0` in the scan report.

## Modes

| Mode | Behavior |
| --- | --- |
| `ldc-sites` (default) | Give each string load site its own string and UTF8 constants. |
| `string-constants` | Separate the `CONSTANT_String -> CONSTANT_Utf8` layer without rewriting bytecode; multiple load sites may still share one string constant. |
| `scan` | Report class counts, string usage sites, sharing, constant pool sizes, and warnings without modifying the JAR. |

In `ldc-sites` mode, `ldc` expands to `ldc_w` only when the new constant pool index exceeds 255. The tool relocates branches, switches, exception tables, line numbers, local variable ranges, and stack map frames to match the rewritten code.

### Stack map fix in 1.0.1

`StackMapTable` uninitialized-object entries refer to the bytecode offset of a `new` instruction. Version 1.0.1 relocates these offsets when code moves and checks that the old and new targets are `new` instruction boundaries. Object-type constant pool indices remain unchanged.

`--verify` parses methods and frames, including unchanged methods, and rejects invalid uninitialized references. A validation failure stops processing before that JAR's output is written. This is structural validation, not full JVM type verification or proof of behavioral equivalence.

## Options

The defaults are `--mode ldc-sites`, `--verify true`, `--fail-on-constant-pool-overflow true`, and `--fail-on-unsupported-attribute true`.

| Option | Description |
| --- | --- |
| `--input <path>` | Single input JAR; use either this or `--input-dir`. |
| `--output <path>` | Output JAR; defaults to `<input-name>_decoupled.jar`. |
| `--input-dir <path>` | Batch input directory. |
| `--output-dir <path>` | Batch output directory; defaults to next to each input JAR. |
| `--include <glob>` | Batch include pattern; default `*.jar`. |
| `--exclude <glob>` | Batch exclude pattern; default none. |
| `--report <path>` | Write a JSON report in addition to the console summary. |
| `--mode <scan\|string-constants\|ldc-sites>` | Select a mode. |

Boolean options accept a bare flag or explicit `true` / `false`, for example `--verify` or `--verify false`. Use double-dash long options.

| Option | Default | Description |
| --- | --- | --- |
| `--dry-run` | `false` | Analyze the requested transformation without writing an output JAR. |
| `--verify` | `true` | Check class structure and uninitialized frame references. |
| `--reproducible` | `false` | Use stable entry ordering and fixed entry timestamps. |
| `--fail-on-constant-pool-overflow` | `true` | Fail when constant pool growth exceeds the JVM limit. |
| `--fail-on-unsupported-attribute` | `true` | Fail on unsupported attributes that may contain bytecode offsets. |
| `--strip-signatures` | `false` | Remove JAR signature files from the output. |
| `--quiet` | `false` | Suppress the console summary. |
| `--verbose` | `false` | Reserved; currently has no effect. |
| `--help` | `false` | Print help. |

## Batch Processing

```bash
java "-Dfile.encoding=UTF-8" -jar jar-string-decoupler.jar --input-dir jars-in --output-dir jars-out --include "*.jar" --exclude "*sources.jar" --report batch-report.json
```

Without `--output-dir`, `jars-in/a.jar` produces `jars-in/a_decoupled.jar`.

## Limitations

- Code attributes `RuntimeVisibleTypeAnnotations` and `RuntimeInvisibleTypeAnnotations` are not supported when rewriting a method.
- Short branches are not widened. Rewriting fails if a 16-bit branch offset goes out of range.
- Old constant pool entries are retained; the tool does not compact the pool or recompute whole-class frames.
- Modifying classes invalidates JAR signatures. Use `--strip-signatures` to remove `META-INF/*.SF`, `*.RSA`, `*.DSA`, and `*.EC` signature files.

## Build and Test

Use JDK 17+ and the included Maven Wrapper. No separate Maven installation is needed.

Windows PowerShell:

```powershell
$env:JAVA_TOOL_OPTIONS = '-Dfile.encoding=UTF-8'
.\mvnw.cmd test
.\mvnw.cmd clean package
```

Linux / macOS:

```bash
export JAVA_TOOL_OPTIONS='-Dfile.encoding=UTF-8'
./mvnw test
./mvnw clean package
```

The build produces `target/jar-string-decoupler-1.0.1-all.jar`, including its runtime dependencies.

Tests use `test-fixtures/jars/sample1.jar`, `sample2.jar`, and generated classes. They cover constant pool and frame encoding boundaries, branches and switches, uninitialized locals and stack values, JVM loading and execution, and preservation of an existing output when validation fails. The 1.0.1 tests pass on JDK 17 and 25.
