# jar-string-decoupler

> [!WARNING]
> 本项目由 LLM vibe coding 生成，代码未经严格审查，请在使用时仔细检查和测试。

English documentation: [README.md](README.md)

运行于 Java 17+ 的命令行工具，让 JAR 中每个 `ldc` / `ldc_w` 字符串使用点都可以独立修改：

```text
每个字符串加载点 -> 独立 CONSTANT_String -> 独立 CONSTANT_Utf8
```

它会拆分多个指令共用的字符串，以及字符串与类名、描述符等元数据共用的 UTF8。已经独立的使用点保持原样；新常量追加到常量池，保留已有索引和 class 版本。

## 快速使用

从 [Releases](https://github.com/jnxyp/jar-string-decoupler/releases) 下载包含依赖的 Jar，或按下文从源码构建，保存为 `jar-string-decoupler.jar`。

以下命令依次演示：使用默认输出路径解耦、指定输出路径及 JSON 报告、扫描结果而不改写：

```bash
java "-Dfile.encoding=UTF-8" -jar jar-string-decoupler.jar --input input.jar
java "-Dfile.encoding=UTF-8" -jar jar-string-decoupler.jar --input input.jar --output output.jar --report report.json
java "-Dfile.encoding=UTF-8" -jar jar-string-decoupler.jar --input output.jar --mode scan --report scan-after.json
```

省略 `--output` 时，`input.jar` 输出为 `input_decoupled.jar`。完整解耦后，扫描报告中的 `sharedStringConstants`、`ldcUtf8SharedByStrings`、`ldcUtf8SharedWithMetadata` 应为 `0`。

## 处理模式

| 模式 | 行为 |
| --- | --- |
| `ldc-sites`（默认） | 为每个字符串加载点分配独立的字符串常量和 UTF8。 |
| `string-constants` | 只拆分 `CONSTANT_String -> CONSTANT_Utf8` 层，不改写字节码；多个加载点仍可能共用字符串常量。 |
| `scan` | 统计 class 数量、字符串使用点、共享关系、常量池大小和警告，不修改 Jar。 |

`ldc-sites` 模式只在新常量池索引超过 255 时将 `ldc` 扩展为 `ldc_w`，并同步调整分支、switch、异常表、行号、局部变量范围和栈映射帧的位置。

### 1.0.1 帧表修复

`StackMapTable` 中的未初始化对象条目记录的是 `new` 指令的字节码偏移。1.0.1 会在代码移动时同步调整该偏移，并检查改写前后的目标均为 `new` 指令边界；对象类型条目中的常量池索引保持不变。

`--verify` 会解析方法和帧表，包括未改写的方法，并拒绝无效的未初始化对象引用。校验失败时，在写入该 Jar 的输出前终止处理。这是结构校验，不等同于 JVM 完整类型验证，也不能证明运行行为完全一致。

## 参数

默认启用 `--mode ldc-sites`、`--verify true`、`--fail-on-constant-pool-overflow true` 和 `--fail-on-unsupported-attribute true`。

| 参数 | 说明 |
| --- | --- |
| `--input <path>` | 单个输入 Jar，与 `--input-dir` 二选一。 |
| `--output <path>` | 输出 Jar，默认 `<输入文件名>_decoupled.jar`。 |
| `--input-dir <path>` | 批处理输入目录。 |
| `--output-dir <path>` | 批处理输出目录，默认写到每个输入 Jar 旁边。 |
| `--include <glob>` | 批处理包含模式，默认 `*.jar`。 |
| `--exclude <glob>` | 批处理排除模式，默认无。 |
| `--report <path>` | 除控制台摘要外，另写入 JSON 报告。 |
| `--mode <scan\|string-constants\|ldc-sites>` | 选择处理模式。 |

布尔参数可直接写 flag，也可显式指定 `true` / `false`，如 `--verify` 或 `--verify false`。参数使用双横杠长选项。

| 参数 | 默认值 | 说明 |
| --- | --- | --- |
| `--dry-run` | `false` | 分析指定改写操作，不写入输出 Jar。 |
| `--verify` | `true` | 检查 class 结构及帧表中的未初始化对象引用。 |
| `--reproducible` | `false` | 使用稳定的条目顺序和固定时间戳。 |
| `--fail-on-constant-pool-overflow` | `true` | 常量池增长超出 JVM 上限时失败。 |
| `--fail-on-unsupported-attribute` | `true` | 遇到不支持且可能携带字节码偏移的属性时失败。 |
| `--strip-signatures` | `false` | 从输出中移除 Jar 签名文件。 |
| `--quiet` | `false` | 不打印控制台摘要。 |
| `--verbose` | `false` | 预留选项，目前无实际作用。 |
| `--help` | `false` | 打印帮助。 |

## 批处理

```bash
java "-Dfile.encoding=UTF-8" -jar jar-string-decoupler.jar --input-dir jars-in --output-dir jars-out --include "*.jar" --exclude "*sources.jar" --report batch-report.json
```

省略 `--output-dir` 时，`jars-in/a.jar` 输出为 `jars-in/a_decoupled.jar`。

## 当前限制

- 改写方法时不支持 Code 内的 `RuntimeVisibleTypeAnnotations` 和 `RuntimeInvisibleTypeAnnotations` 属性。
- 不扩展短分支指令，16 位分支偏移超出范围时改写失败。
- 保留旧常量池项，不压缩常量池，也不重新计算整个类的帧表。
- 修改 class 后 Jar 签名会失效。可用 `--strip-signatures` 移除 `META-INF/*.SF`、`*.RSA`、`*.DSA`、`*.EC` 签名文件。

## 构建与测试

使用 JDK 17+ 和仓库自带的 Maven Wrapper，无需单独安装 Maven。

Windows PowerShell：

```powershell
$env:JAVA_TOOL_OPTIONS = '-Dfile.encoding=UTF-8'
.\mvnw.cmd test
.\mvnw.cmd clean package
```

Linux / macOS：

```bash
export JAVA_TOOL_OPTIONS='-Dfile.encoding=UTF-8'
./mvnw test
./mvnw clean package
```

产物为 `target/jar-string-decoupler-1.0.1-all.jar`，已包含运行依赖。

测试使用 `test-fixtures/jars/sample1.jar`、`sample2.jar` 及动态生成的类，覆盖常量池和帧编码边界、分支与 switch、局部变量及操作数栈中的未初始化对象、JVM 加载执行，以及校验失败时保留已有输出。1.0.1 的测试已在 JDK 17、25 下通过。
