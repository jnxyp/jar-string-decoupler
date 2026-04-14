# jar-string-decoupler

> [!WARNING]
> This project was generated through LLM vibe coding. The code has not been rigorously reviewed. Please inspect and test it carefully before use.

中文文档：[README_CN.md](README_CN.md)

`jar-string-decoupler` is a command line tool for processing Java JAR files. Its purpose is to make string literals inside a JAR editable on a 1:1 usage-site basis, while reducing accidental side effects or code logic breakage.

String constants in Java class files are often reused: multiple `ldc` instructions may point to the same `CONSTANT_String`, multiple `CONSTANT_String` entries may point to the same `CONSTANT_Utf8`, and the same UTF8 entry may also be referenced by class names, method names, field names, descriptors, or attribute names. Editing strings directly by constant pool text can easily touch unrelated strings or metadata.

This tool decouples string constant structures toward `each string ldc site -> unique CONSTANT_String -> unique CONSTANT_Utf8`. Already isolated string usage sites are left unchanged.

## Quick Start

Download the latest version from [Releases](https://github.com/jnxyp/jar-string-decoupler/releases) and save it as `jar-string-decoupler.jar`.

Decouple `input.jar`:

```bash
java -jar jar-string-decoupler.jar --input input.jar
```

The output file is `input_decoupled.jar`.

Choose an output file:

```bash
java -jar jar-string-decoupler.jar --input input.jar --output output.jar
```

Write a JSON report:

```bash
java -jar jar-string-decoupler.jar --input input.jar --report report.json
```

Scan the rewritten JAR:

```bash
java -jar jar-string-decoupler.jar --input input_decoupled.jar --mode scan --report scan-after.json
```

After full decoupling, `sharedStringConstants`, `ldcUtf8SharedByStrings`, and `ldcUtf8SharedWithMetadata` should be `0` in the scan report.

## Options

Recommended full-decoupling defaults are enabled by default: `--mode ldc-sites`, `--verify true`, `--fail-on-constant-pool-overflow true`, and `--fail-on-unsupported-attribute true`.

Input and output options:

| Option | Description |
| --- | --- |
| `--input <path>` | Single input JAR. |
| `--output <path>` | Single output JAR. If omitted, output is `<original-name>_decoupled.jar`, for example `game.jar -> game_decoupled.jar`. |
| `--input-dir <path>` | Batch input directory. |
| `--output-dir <path>` | Batch output directory. If omitted, output is written next to each input JAR. |
| `--include <glob>` | Batch include glob. Default: `*.jar`. |
| `--exclude <glob>` | Batch exclude glob. Default: none. |
| `--report <path>` | Write a JSON report. If omitted, only a console summary is printed. |
| `--mode <scan\|string-constants\|ldc-sites>` | Processing mode. Default: `ldc-sites`. |

Boolean options can be bare flags or explicit `true` / `false` values. `--verify`, `--verify true`, and `--verify false` are all valid. Only double-dash long options are supported; `-verify false` is not.

| Option | Default | Description |
| --- | --- | --- |
| `--dry-run [true\|false]` | `false` | Analyze without writing output. |
| `--verify [true\|false]` | `true` | Parse rewritten classes with ASM to make sure class structures are readable. |
| `--reproducible [true\|false]` | `false` | Use stable JAR entry ordering and fixed output entry timestamps. |
| `--fail-on-constant-pool-overflow [true\|false]` | `true` | Fail if constant pool growth would exceed the JVM limit. |
| `--fail-on-unsupported-attribute [true\|false]` | `true` | Fail when an unsupported attribute may contain bytecode offsets. |
| `--strip-signatures [true\|false]` | `false` | Remove signature files such as `META-INF/*.SF`, `*.RSA`, `*.DSA`, and `*.EC`. |
| `--quiet [true\|false]` | `false` | Suppress the console summary. |
| `--verbose [true\|false]` | `false` | Reserved for more detailed output. |
| `--help [true\|false]` | `false` | Print help. |

## Modes

### `scan`

Scans only and does not modify the JAR.

```bash
java -jar jar-string-decoupler.jar --input input.jar --mode scan --report scan.json
```

The report includes class counts, string `ldc` / `ldc_w` usage sites, shared `CONSTANT_String`, shared `CONSTANT_Utf8`, UTF8 entries referenced by both loaded strings and metadata, constant pool sizes, warnings, and per-class details. It is useful before and after rewriting.

### `string-constants`

Decouples only the `CONSTANT_String -> CONSTANT_Utf8` layer. It does not rewrite method bytecode, so it cannot guarantee that every `ldc` usage site is independent.

```bash
java -jar jar-string-decoupler.jar --input input.jar --mode string-constants
```

This mode handles multiple `CONSTANT_String` entries sharing one `CONSTANT_Utf8`, and string UTF8 entries also referenced by class names, method names, field names, descriptors, and similar metadata. It appends new UTF8 entries only when needed.

### `ldc-sites`

Full decoupling mode, and the default. Its target is `each string ldc / ldc_w site -> unique CONSTANT_String -> unique CONSTANT_Utf8`.

```bash
java -jar jar-string-decoupler.jar --input input.jar
```

This mode rewrites method `Code` attributes and updates normal branch offsets, `tableswitch`, `lookupswitch`, exception tables, `LineNumberTable`, `LocalVariableTable`, `LocalVariableTypeTable`, and `StackMapTable`.

It does not rewrite every string load site unconditionally: already isolated load sites are left unchanged; `ldc` remains `ldc` when the new constant pool index is `<= 255`; `ldc` expands to `ldc_w` only when the index no longer fits in one byte.

## Batch Processing

```bash
java -jar jar-string-decoupler.jar \
  --input-dir jars-in \
  --output-dir jars-out \
  --include "*.jar" \
  --exclude "*sources.jar" \
  --report batch-report.json
```

If `--output-dir` is omitted, output is written next to each input JAR, for example `jars-in/a.jar -> jars-in/a_decoupled.jar`.

## Signed JARs

After class files are modified, the original JAR signature becomes invalid. The tool reports signed JARs. To remove `META-INF/*.SF`, `*.RSA`, `*.DSA`, and `*.EC` signature files from the output, use:

```bash
java -jar jar-string-decoupler.jar --input input.jar --strip-signatures
```

## Current Limitations

- `RuntimeVisibleTypeAnnotations` and `RuntimeInvisibleTypeAnnotations` inside Code attributes are not currently supported because they may carry bytecode offsets.
- Conditional branch widening is not implemented. If a rewritten normal 16-bit branch offset goes out of range, the tool fails instead of silently generating an invalid class.
- The tool decouples by appending new constants. It does not remove or compact old constant pool entries.
- `--verify` only checks that class structures can be parsed by ASM. It does not execute the JAR and does not prove behavioral equivalence.

## Development

Requires Java 17+ and the Maven Wrapper included in this repository.

| Command | Purpose |
| --- | --- |
| `./mvnw -v` | Show Maven and Java versions. |
| `./mvnw test` | Run tests. |
| `./mvnw package` | Build the fat jar at `target/jar-string-decoupler-1.0.0-all.jar`. |

Test fixture JARs are in `test-fixtures/jars/sample1.jar` and `test-fixtures/jars/sample2.jar`.
