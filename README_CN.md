# jar-string-decoupler

> [!WARNING]
> 本项目由 LLM vibe coding 生成，代码未经严格审查，请在使用时仔细检查和测试。

English documentation: [README.md](README.md)

`jar-string-decoupler` 是一个处理 Java JAR 的命令行工具。它的目的，是让 JAR 里的字符串字面量可以按“使用点”进行 1:1 修改，同时尽量避免副作用或破坏代码逻辑。

Java class 文件里的字符串常量经常会被复用：多个 `ldc` 指令可能指向同一个 `CONSTANT_String`，多个 `CONSTANT_String` 也可能指向同一个 `CONSTANT_Utf8`，同一个 UTF8 还可能被类名、方法名、字段名、描述符或属性名引用。直接按常量池字符串修改时，很容易本来只想改一个字符串使用点，却误伤其它字符串或元数据。

这个工具会把字符串常量结构解耦，目标是让 `每个字符串 ldc 使用点 -> 独立 CONSTANT_String -> 独立 CONSTANT_Utf8`。已经独立的字符串使用点不会被无意义改写。

## 快速使用

从 [Release](https://github.com/jnxyp/jar-string-decoupler/releases) 页面下载最新版本，保存为 `jar-string-decoupler.jar`。

对待处理文件 `input.jar` 进行解耦：

```bash
java -jar jar-string-decoupler.jar --input input.jar
```

输出文件为 `input_decoupled.jar`。

指定输出文件：

```bash
java -jar jar-string-decoupler.jar --input input.jar --output output.jar
```

输出 JSON 报告：

```bash
java -jar jar-string-decoupler.jar --input input.jar --report report.json
```

改写后可以扫描输出 JAR：

```bash
java -jar jar-string-decoupler.jar --input input_decoupled.jar --mode scan --report scan-after.json
```

完整解耦后，扫描报告里的 `sharedStringConstants`、`ldcUtf8SharedByStrings`、`ldcUtf8SharedWithMetadata` 应该为 `0`。

## 参数

默认启用完整解耦推荐参数：`--mode ldc-sites`、`--verify true`、`--fail-on-constant-pool-overflow true`、`--fail-on-unsupported-attribute true`。

输入输出参数：

| 参数 | 说明 |
| --- | --- |
| `--input <path>` | 单个输入 JAR。 |
| `--output <path>` | 单个输出 JAR。省略时输出为 `<原文件名>_decoupled.jar`，例如 `game.jar -> game_decoupled.jar`。 |
| `--input-dir <path>` | 批处理输入目录。 |
| `--output-dir <path>` | 批处理输出目录。省略时输出到每个输入 JAR 旁边。 |
| `--include <glob>` | 批处理 include glob，默认 `*.jar`。 |
| `--exclude <glob>` | 批处理 exclude glob，默认无。 |
| `--report <path>` | 输出 JSON report。省略时只打印控制台摘要。 |
| `--mode <scan\|string-constants\|ldc-sites>` | 处理模式，默认 `ldc-sites`。 |

布尔参数可以只写 flag，也可以显式写 `true` 或 `false`，例如 `--verify`、`--verify true`、`--verify false` 都合法。只支持双横杠长参数，不支持 `-verify false`。

| 参数 | 默认值 | 说明 |
| --- | --- | --- |
| `--dry-run [true\|false]` | `false` | 只分析，不写输出。 |
| `--verify [true\|false]` | `true` | 用 ASM 解析重写后的 class，确认 class 结构可读。 |
| `--reproducible [true\|false]` | `false` | 固定输出 JAR entry 时间戳，并使用稳定 entry 顺序。 |
| `--fail-on-constant-pool-overflow [true\|false]` | `true` | 常量池增长超过 JVM 上限时直接失败。 |
| `--fail-on-unsupported-attribute [true\|false]` | `true` | 遇到暂不支持但可能包含 bytecode offset 的属性时直接失败。 |
| `--strip-signatures [true\|false]` | `false` | 移除 `META-INF/*.SF`、`*.RSA`、`*.DSA`、`*.EC` 等签名文件。 |
| `--quiet [true\|false]` | `false` | 不打印控制台摘要。 |
| `--verbose [true\|false]` | `false` | 保留给更详细输出使用。 |
| `--help [true\|false]` | `false` | 打印帮助。 |

## 三种模式

### `scan`

只扫描，不修改 JAR。

```bash
java -jar jar-string-decoupler.jar --input input.jar --mode scan --report scan.json
```

报告会统计 class 数量、字符串 `ldc` / `ldc_w` 使用点数量、共享 `CONSTANT_String`、共享 `CONSTANT_Utf8`、被字符串加载点和元数据同时引用的 UTF8、常量池大小、warning 和逐 class 详情。适合在改写前后各跑一次。

### `string-constants`

只解耦常量池里的 `CONSTANT_String -> CONSTANT_Utf8` 这一层，不修改方法字节码，所以不能保证每个 `ldc` 使用点都独立。

```bash
java -jar jar-string-decoupler.jar --input input.jar --mode string-constants
```

这个模式会处理多个 `CONSTANT_String` 共享同一个 `CONSTANT_Utf8`，以及字符串使用的 UTF8 同时被类名、方法名、字段名、描述符等元数据引用的情况。它只在必要时追加新的 UTF8，已经独占的映射不会被改。

### `ldc-sites`

完整解耦模式，也是默认模式。目标是 `每个字符串 ldc / ldc_w 使用点 -> 独立 CONSTANT_String -> 独立 CONSTANT_Utf8`。

```bash
java -jar jar-string-decoupler.jar --input input.jar
```

该模式会重写方法 `Code` 属性，并更新普通 branch offset、`tableswitch`、`lookupswitch`、exception table、`LineNumberTable`、`LocalVariableTable`、`LocalVariableTypeTable` 和 `StackMapTable`。

它不会无条件改写所有字符串加载点：已经独立的加载点不改；新常量池 index 小于等于 255 时，`ldc` 仍保持 `ldc`；只有 index 超出 1 字节范围时，才把 `ldc` 扩成 `ldc_w`。

## 批处理

```bash
java -jar jar-string-decoupler.jar \
  --input-dir jars-in \
  --output-dir jars-out \
  --include "*.jar" \
  --exclude "*sources.jar" \
  --report batch-report.json
```

省略 `--output-dir` 时，输出会写到每个输入 JAR 旁边，例如 `jars-in/a.jar -> jars-in/a_decoupled.jar`。

## 签名 JAR

修改 class 后，原 JAR 签名会失效。工具会报告签名 JAR；如果希望输出时移除 `META-INF/*.SF`、`*.RSA`、`*.DSA`、`*.EC` 等签名文件，使用：

```bash
java -jar jar-string-decoupler.jar --input input.jar --strip-signatures
```

## 当前限制

- Code 属性内的 `RuntimeVisibleTypeAnnotations` 和 `RuntimeInvisibleTypeAnnotations` 暂不支持，因为它们可能携带 bytecode offset。
- 条件分支 widening 暂未实现。如果重写后普通 16-bit branch offset 超出范围，会失败，而不是静默生成错误 class。
- 工具通过追加新常量实现解耦，不会删除或压缩旧常量池项。
- `--verify` 只验证 class 结构可被 ASM 解析，不会执行 JAR，也不能证明运行行为完全一致。

## 开发环境

要求 Java 17+，使用仓库自带 Maven Wrapper。

| 命令 | 用途 |
| --- | --- |
| `./mvnw -v` | 查看 Maven 和 Java 版本。 |
| `./mvnw test` | 运行测试。 |
| `./mvnw package` | 打包 fat jar，输出 `target/jar-string-decoupler-1.0.0-all.jar`。 |

测试样本位于 `test-fixtures/jars/sample1.jar` 和 `test-fixtures/jars/sample2.jar`。
