# jar-string-decoupler

> [!WARNING]
> 本项目由 LLM vibe coding 生成，代码未经严格审查，请在使用时仔细检查和测试。

English documentation: [README.md](README.md)

`jar-string-decoupler` 是一个用于处理 Java JAR 的命令行工具。它的目的，是让 JAR 里的字符串字面量可以被后续工具按“使用点”进行 1:1 修改，同时尽量避免副作用。

Java class 文件里的字符串常量经常会被复用。例如，多个 `ldc` 指令可能指向同一个 `CONSTANT_String`，多个 `CONSTANT_String` 也可能指向同一个 `CONSTANT_Utf8`。同一个 UTF8 还可能同时被类名、方法名、字段名、描述符或属性名引用。

如果直接按常量池字符串修改，就可能出现这种问题：

```text
本来只想改一个字符串显示点
结果同名方法、字段、描述符，或者其它字符串使用点也被一起改了
```

这个工具会把字符串常量结构解耦，使最终结果尽量满足：

```text
每个字符串 ldc 使用点 -> 独立 CONSTANT_String -> 独立 CONSTANT_Utf8
```

这样后续修改 JAR 内字符串时，可以更接近“一个字符串使用点对应一个可修改项”，不容易破坏代码逻辑或误伤其它常量池用途。

工具只在必要时重写。已经独立的字符串使用点不会被无意义改写。

## 最简单用法

假设你已经有一个 fat jar：

```text
jar-string-decoupler.jar
```

最小命令只需要传入输入 JAR：

```bash
java -jar jar-string-decoupler.jar --input input.jar
```

默认会执行完整解耦模式，并在输入 JAR 同目录生成：

```text
input_decoupled.jar
```

默认启用的关键参数是：

```text
--mode ldc-sites
--verify true
--fail-on-constant-pool-overflow true
--fail-on-unsupported-attribute true
```

如果要指定输出位置：

```bash
java -jar jar-string-decoupler.jar \
  --input input.jar \
  --output output.jar
```

如果要输出 JSON 报告：

```bash
java -jar jar-string-decoupler.jar \
  --input input.jar \
  --output output.jar \
  --report report.json
```

改写后可以再扫描输出 JAR：

```bash
java -jar jar-string-decoupler.jar \
  --input output.jar \
  --mode scan \
  --report scan-after.json
```

完整解耦后，扫描报告里这些字段应该为 `0`：

```text
sharedStringConstants
ldcUtf8SharedByStrings
ldcUtf8SharedWithMetadata
```

## 参数说明

### 输入输出

```text
--input <path>
```

单个输入 JAR。

```text
--output <path>
```

单个输出 JAR。默认是输入 JAR 同目录下的：

```text
<原文件名>_decoupled.jar
```

例如：

```text
game.jar -> game_decoupled.jar
```

```text
--input-dir <path>
```

批处理输入目录。

```text
--output-dir <path>
```

批处理输出目录。如果不提供，则每个输出 JAR 都写到对应输入 JAR 旁边，文件名加 `_decoupled`。

```text
--include <glob>
```

批处理 include glob，默认：

```text
*.jar
```

```text
--exclude <glob>
```

批处理 exclude glob，默认无。

### 模式

```text
--mode <scan|string-constants|ldc-sites>
```

默认：

```text
ldc-sites
```

三种模式的区别见后面的“模式说明”。

### 报告

```text
--report <path>
```

输出 JSON report。默认不输出 report 文件，只在控制台打印摘要。

### 布尔参数

布尔参数可以只写 flag，也可以显式写 `true` 或 `false`。

下面三种写法都合法：

```bash
--verify
--verify true
--verify false
```

只支持双横杠长参数，不支持 `-verify false` 这种单横杠写法。

可用布尔参数：

```text
--dry-run [true|false]
```

只分析，不写输出。默认 `false`。

```text
--verify [true|false]
```

用 ASM 解析重写后的 class，确认 class 结构可读。默认 `true`。

```text
--reproducible [true|false]
```

固定输出 JAR entry 时间戳，并使用稳定 entry 顺序。默认 `false`。

```text
--fail-on-constant-pool-overflow [true|false]
```

如果常量池增长会超过 JVM 上限，默认直接失败。默认 `true`。

```text
--fail-on-unsupported-attribute [true|false]
```

遇到当前暂不支持但可能包含 bytecode offset 的属性时，默认直接失败。默认 `true`。

```text
--strip-signatures [true|false]
```

移除 `META-INF/*.SF`、`*.RSA`、`*.DSA`、`*.EC` 等签名文件。默认 `false`。

```text
--quiet [true|false]
```

不打印控制台摘要。默认 `false`。

```text
--verbose [true|false]
```

保留给更详细输出使用。默认 `false`。

```text
--help [true|false]
```

打印帮助。默认 `false`。

## 三种模式

### `scan`

只扫描，不修改 JAR。

示例：

```bash
java -jar jar-string-decoupler.jar \
  --input input.jar \
  --mode scan \
  --report scan.json
```

它会统计：

- class 数量；
- 字符串 `ldc` / `ldc_w` 使用点数量；
- 哪些 `ldc` 共享同一个 `CONSTANT_String`；
- 哪些 `CONSTANT_String` 共享同一个 `CONSTANT_Utf8`；
- 哪些被字符串加载点使用的 UTF8 同时被元数据引用；
- 每个 class 的常量池大小；
- warning 和逐 class 详情。

`scan` 适合在改写前后各跑一次，用来确认输入情况和输出结果。

### `string-constants`

只解耦常量池里的这一层：

```text
CONSTANT_String -> CONSTANT_Utf8
```

示例：

```bash
java -jar jar-string-decoupler.jar \
  --input input.jar \
  --mode string-constants
```

这个模式不会修改方法字节码，所以它不能保证“每个 `ldc` 使用点都独立”。

它能解决的问题是：

```text
多个 CONSTANT_String 共享同一个 CONSTANT_Utf8
CONSTANT_String 使用的 UTF8 同时被类名、方法名、字段名、描述符等元数据引用
```

它只在必要时追加新的 UTF8。已经独占的 `CONSTANT_String -> CONSTANT_Utf8` 不会被改。

### `ldc-sites`

完整解耦模式，也是默认模式。

目标是：

```text
每个字符串 ldc / ldc_w 使用点 -> 独立 CONSTANT_String -> 独立 CONSTANT_Utf8
```

示例：

```bash
java -jar jar-string-decoupler.jar --input input.jar
```

或显式写出：

```bash
java -jar jar-string-decoupler.jar \
  --input input.jar \
  --mode ldc-sites
```

该模式会重写方法 `Code` 属性，并更新相关 offset 信息，包括：

- 普通 branch offset；
- `tableswitch`；
- `lookupswitch`；
- exception table；
- `LineNumberTable`；
- `LocalVariableTable`；
- `LocalVariableTypeTable`；
- `StackMapTable`。

它不会无条件改写所有字符串加载点：

- 已经独立的加载点不改；
- 新常量池 index 小于等于 255 时，`ldc` 仍保持 `ldc`；
- 只有 index 超出 1 字节范围时，才把 `ldc` 扩成 `ldc_w`。

## 批处理示例

```bash
java -jar jar-string-decoupler.jar \
  --input-dir jars-in \
  --output-dir jars-out \
  --include "*.jar" \
  --exclude "*sources.jar" \
  --report batch-report.json
```

如果省略 `--output-dir`：

```bash
java -jar jar-string-decoupler.jar --input-dir jars-in
```

则输出会写到每个输入 JAR 旁边：

```text
jars-in/a.jar -> jars-in/a_decoupled.jar
jars-in/b.jar -> jars-in/b_decoupled.jar
```

## 签名 JAR

如果输入 JAR 中存在签名文件：

```text
META-INF/*.SF
META-INF/*.RSA
META-INF/*.DSA
META-INF/*.EC
```

修改 class 后原签名会失效。

工具会报告签名 JAR。如果希望输出时移除这些签名文件：

```bash
java -jar jar-string-decoupler.jar \
  --input input.jar \
  --strip-signatures
```

## 当前限制

- Code 属性内的 `RuntimeVisibleTypeAnnotations` 和 `RuntimeInvisibleTypeAnnotations` 暂不支持，因为它们可能携带 bytecode offset。
- 条件分支 widening 暂未实现。如果重写后普通 16-bit branch offset 超出范围，会失败，而不是静默生成错误 class。
- 工具通过追加新常量实现解耦，不会删除或压缩旧常量池项。
- `--verify` 只验证 class 结构可被 ASM 解析，不会执行 JAR，也不能证明运行行为完全一致。

## 开发环境

开发要求：

- Java 17+
- 使用仓库自带 Maven Wrapper

查看 Maven 和 Java 版本：

```bash
./mvnw -v
```

运行测试：

```bash
./mvnw test
```

打包 fat jar：

```bash
./mvnw package
```

生成文件：

```text
target/jar-string-decoupler-1.0.0-all.jar
```

测试样本位于：

```text
test-fixtures/jars/sample1.jar
test-fixtures/jars/sample2.jar
```
