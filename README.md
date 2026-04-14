# jar-string-decoupler

> [!WARNING]
> This project was generated through LLM vibe coding. The code has not been rigorously reviewed. Please inspect and test it carefully before use.

中文文档：[README_CN.md](README_CN.md)

`jar-string-decoupler` is a command line tool for processing Java JAR files. Its purpose is to make string literals inside a JAR easier to modify on a 1:1 usage-site basis, while avoiding accidental side effects.

String constants in Java class files are often reused. Multiple `ldc` instructions may point to the same `CONSTANT_String`, and multiple `CONSTANT_String` entries may point to the same `CONSTANT_Utf8`. The same UTF8 entry may also be referenced by class names, method names, field names, descriptors, or attribute names.

If a tool edits strings directly by constant pool text, it can easily cause this kind of problem:

```text
only one string usage site was meant to change
but a method name, field name, descriptor, or another string usage site changed too
```

This tool decouples string constant structures so the final result aims to satisfy:

```text
each string ldc site -> its own CONSTANT_String -> its own CONSTANT_Utf8
```

That makes later string edits closer to “one string usage site, one editable item”, reducing the risk of breaking code logic or touching unrelated constant pool uses.

The tool rewrites only when needed. Already isolated string usage sites are left unchanged.

## Minimal Usage

Assume you have a fat jar named:

```text
jar-string-decoupler.jar
```

The minimum command only needs an input JAR:

```bash
java -jar jar-string-decoupler.jar --input input.jar
```

By default, the tool runs full decoupling mode and writes the output next to the input JAR:

```text
input_decoupled.jar
```

The important recommended defaults are:

```text
--mode ldc-sites
--verify true
--fail-on-constant-pool-overflow true
--fail-on-unsupported-attribute true
```

To choose an output path:

```bash
java -jar jar-string-decoupler.jar \
  --input input.jar \
  --output output.jar
```

To write a JSON report:

```bash
java -jar jar-string-decoupler.jar \
  --input input.jar \
  --output output.jar \
  --report report.json
```

After rewriting, scan the output JAR:

```bash
java -jar jar-string-decoupler.jar \
  --input output.jar \
  --mode scan \
  --report scan-after.json
```

After full decoupling, these scan report fields should be `0`:

```text
sharedStringConstants
ldcUtf8SharedByStrings
ldcUtf8SharedWithMetadata
```

## Options

### Input And Output

```text
--input <path>
```

Single input JAR.

```text
--output <path>
```

Single output JAR. By default, the output is written next to the input JAR:

```text
<original-name>_decoupled.jar
```

Example:

```text
game.jar -> game_decoupled.jar
```

```text
--input-dir <path>
```

Batch input directory.

```text
--output-dir <path>
```

Batch output directory. If omitted, each output JAR is written next to its input JAR with `_decoupled` added to the name.

```text
--include <glob>
```

Batch include glob. Default:

```text
*.jar
```

```text
--exclude <glob>
```

Batch exclude glob. Default: none.

### Mode

```text
--mode <scan|string-constants|ldc-sites>
```

Default:

```text
ldc-sites
```

The three modes are explained in the “Modes” section below.

### Report

```text
--report <path>
```

Write a JSON report. By default, no report file is written; only a console summary is printed.

### Boolean Options

Boolean options can be used as bare flags or with explicit `true` / `false` values.

All three forms are valid:

```bash
--verify
--verify true
--verify false
```

Only double-dash long options are supported. Single-dash forms such as `-verify false` are not supported.

Available boolean options:

```text
--dry-run [true|false]
```

Analyze without writing output. Default: `false`.

```text
--verify [true|false]
```

Parse rewritten classes with ASM to make sure the generated class structure is readable. Default: `true`.

```text
--reproducible [true|false]
```

Use stable JAR entry ordering and fixed output entry timestamps. Default: `false`.

```text
--fail-on-constant-pool-overflow [true|false]
```

Fail if constant pool growth would exceed the JVM limit. Default: `true`.

```text
--fail-on-unsupported-attribute [true|false]
```

Fail when an unsupported attribute may contain bytecode offsets. Default: `true`.

```text
--strip-signatures [true|false]
```

Remove signature files such as `META-INF/*.SF`, `*.RSA`, `*.DSA`, and `*.EC`. Default: `false`.

```text
--quiet [true|false]
```

Suppress the console summary. Default: `false`.

```text
--verbose [true|false]
```

Reserved for more detailed output. Default: `false`.

```text
--help [true|false]
```

Print help. Default: `false`.

## Modes

### `scan`

Scans only. It does not modify the JAR.

Example:

```bash
java -jar jar-string-decoupler.jar \
  --input input.jar \
  --mode scan \
  --report scan.json
```

It reports:

- class count;
- number of string `ldc` / `ldc_w` usage sites;
- which `ldc` sites share the same `CONSTANT_String`;
- which `CONSTANT_String` entries share the same `CONSTANT_Utf8`;
- which UTF8 entries used by loaded strings are also referenced by metadata;
- constant pool size per class;
- warnings and per-class details.

`scan` is useful before and after rewriting: first to inspect the input, then to confirm the output.

### `string-constants`

Decouples only this constant-pool layer:

```text
CONSTANT_String -> CONSTANT_Utf8
```

Example:

```bash
java -jar jar-string-decoupler.jar \
  --input input.jar \
  --mode string-constants
```

This mode does not rewrite method bytecode, so it cannot guarantee that every `ldc` usage site is independent.

It addresses:

```text
multiple CONSTANT_String entries sharing the same CONSTANT_Utf8
CONSTANT_String UTF8 entries also being used by class names, method names, field names, descriptors, etc.
```

It appends new UTF8 entries only when needed. Already isolated `CONSTANT_String -> CONSTANT_Utf8` pairs are not changed.

### `ldc-sites`

Full decoupling mode. This is the default mode.

Target:

```text
each string ldc / ldc_w site -> unique CONSTANT_String -> unique CONSTANT_Utf8
```

Example:

```bash
java -jar jar-string-decoupler.jar --input input.jar
```

Or explicitly:

```bash
java -jar jar-string-decoupler.jar \
  --input input.jar \
  --mode ldc-sites
```

This mode rewrites method `Code` attributes and updates related offsets, including:

- normal branch offsets;
- `tableswitch`;
- `lookupswitch`;
- exception tables;
- `LineNumberTable`;
- `LocalVariableTable`;
- `LocalVariableTypeTable`;
- `StackMapTable`.

It does not rewrite every string load site unconditionally:

- already isolated load sites are left unchanged;
- `ldc` remains `ldc` when the new constant pool index is `<= 255`;
- `ldc` is expanded to `ldc_w` only when the index no longer fits in one byte.

## Batch Example

```bash
java -jar jar-string-decoupler.jar \
  --input-dir jars-in \
  --output-dir jars-out \
  --include "*.jar" \
  --exclude "*sources.jar" \
  --report batch-report.json
```

If `--output-dir` is omitted:

```bash
java -jar jar-string-decoupler.jar --input-dir jars-in
```

Outputs are written next to each input JAR:

```text
jars-in/a.jar -> jars-in/a_decoupled.jar
jars-in/b.jar -> jars-in/b_decoupled.jar
```

## Signed JARs

If the input JAR contains signature files:

```text
META-INF/*.SF
META-INF/*.RSA
META-INF/*.DSA
META-INF/*.EC
```

the original signature becomes invalid after class files are modified.

The tool reports signed JARs. To remove these signature files from the output:

```bash
java -jar jar-string-decoupler.jar \
  --input input.jar \
  --strip-signatures
```

## Current Limitations

- `RuntimeVisibleTypeAnnotations` and `RuntimeInvisibleTypeAnnotations` inside Code attributes are not currently supported because they may carry bytecode offsets.
- Conditional branch widening is not implemented. If a rewritten normal 16-bit branch offset goes out of range, the tool fails instead of silently generating an invalid class.
- The tool decouples by appending new constants. It does not remove or compact old constant pool entries.
- `--verify` only checks that class structures can be parsed by ASM. It does not execute the JAR and does not prove behavioral equivalence.

## Development

Development requirements:

- Java 17+
- Maven Wrapper from this repository

Show Maven and Java versions:

```bash
./mvnw -v
```

Run tests:

```bash
./mvnw test
```

Build the fat jar:

```bash
./mvnw package
```

Generated file:

```text
target/jar-string-decoupler-1.0.0-all.jar
```

Test fixture JARs:

```text
test-fixtures/jars/sample1.jar
test-fixtures/jars/sample2.jar
```
