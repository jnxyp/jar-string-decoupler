# 通用 JAR 字符串常量解耦工具设计说明

本文档用于描述一个独立仓库/独立工具的实现计划。该工具不绑定任何具体游戏或翻译项目，目标是对任意 Java JAR 文件中的字符串常量进行结构性解耦，使后续的字符串提取、替换、翻译流程更加安全。

## 一、目标

构建一个独立的 Java 命令行工具：

```text
输入：任意 .jar 文件
输出：行为等价、但字符串常量池结构已解耦的 .jar 文件
```

核心目标不变量：

```text
每一个加载字符串字面量的 ldc / ldc_w 指令，都指向自己独占的 CONSTANT_String；
每一个这样的 CONSTANT_String，又指向自己独占的 CONSTANT_Utf8。
```

换句话说，最终希望达到：

```text
每个字符串加载点 -> 独立 CONSTANT_String -> 独立 CONSTANT_Utf8
```

这样后续工具在修改某个字符串时，不会误伤：

- 其它字符串使用点；
- 其它 `CONSTANT_String`；
- 类名；
- 方法名；
- 字段名；
- 方法描述符；
- 字段描述符；
- 属性名；
- 其它任何非字符串用途的 `CONSTANT_Utf8`。

全局重写原则：

```text
所有模式都只在必要时重写。
```

也就是说：

- 已经满足目标不变量的结构不应被重写；
- 不应为了“统一处理”而无条件追加常量池项；
- 不应无条件把 `ldc` 改成 `ldc_w`；
- 只有当某个共享关系、索引范围或结构约束会破坏目标不变量时，才进行最小必要修改；
- 报告中必须区分“扫描发现的问题数量”和“实际执行的重写数量”。

## 二、背景：JVM 中字符串常量的结构

Java class 文件中，一个字符串字面量通常由两层常量池结构组成：

```text
CONSTANT_String_info {
    u1 tag;          // 8
    u2 string_index; // 指向 CONSTANT_Utf8
}
```

字节码中通过以下指令加载：

```text
ldc   #N
ldc_w #N
```

其中 `#N` 指向的是 `CONSTANT_String`，而不是直接指向 `CONSTANT_Utf8`。

需要注意：

- 多个 `ldc` 指令可以指向同一个 `CONSTANT_String`。
- 多个 `CONSTANT_String` 可以指向同一个 `CONSTANT_Utf8`。
- 一个被 `CONSTANT_String` 引用的 `CONSTANT_Utf8`，也可能同时被非字符串结构引用，例如：
  - `CONSTANT_Class`
  - `CONSTANT_NameAndType`
  - 方法名
  - 字段名
  - 描述符
  - 属性名
- JVM 规范没有要求这些结构唯一。
- `javac` 实际上也经常会让重复字符串字面量复用同一个 `CONSTANT_String`。

示例，解耦前：

```text
#10 = Utf8 points
#20 = String #10
#31 = String #10
#45 = NameAndType #10:#44

methodA:
  ldc #20

methodB:
  ldc #20

methodC:
  ldc #31
```

理想解耦后：

```text
#10 = Utf8 points              // 原有元数据继续保留
#20 = String #10               // 原有常量可以保留，但不再由新 ldc 使用
#31 = String #10
#45 = NameAndType #10:#44

#100 = Utf8 points
#101 = String #100

#102 = Utf8 points
#103 = String #102

#104 = Utf8 points
#105 = String #104

methodA:
  ldc_w #101

methodB:
  ldc_w #103

methodC:
  ldc_w #105
```

这样每一个字符串使用点都可以被后续工具独立修改。

## 三、功能模式

工具建议至少支持三种模式。

### 1. scan

只扫描，不修改 JAR。

输出报告内容：

- 总 class 数；
- 总字符串 `ldc` 使用点数量；
- 哪些 `ldc` 共享同一个 `CONSTANT_String`；
- 哪些 `CONSTANT_String` 共享同一个 `CONSTANT_Utf8`；
- 哪些 `CONSTANT_Utf8` 同时被字符串和非字符串结构引用；
- 各 class 的常量池大小；
- 哪些 class 接近 `65535` 常量池项上限。

### 2. string-constants

只在 `CONSTANT_String -> CONSTANT_Utf8` 层面解耦。

对每一个 `CONSTANT_String`，仅当它当前指向的 `CONSTANT_Utf8` 不是该 `CONSTANT_String` 独占时才重写：

1. 读取它当前指向的 UTF8 文本；
2. 追加一个新的 `CONSTANT_Utf8`，内容相同；
3. 将该 `CONSTANT_String.string_index` 改为新 UTF8 的 index。

如果某个 `CONSTANT_String` 已经指向自己独占的 `CONSTANT_Utf8`，且该 UTF8 没有被任何非字符串元数据引用，则不修改它。

该模式不修改方法字节码。

它能保证：

- 不存在两个 `CONSTANT_String` 指向同一个 `CONSTANT_Utf8`；
- 不存在某个 `CONSTANT_String` 指向的 UTF8 同时被非字符串结构引用。

但它不能保证：

- 多个 `ldc` 不共享同一个 `CONSTANT_String`。

### 3. ldc-sites

完整解耦模式。

对每一个加载字符串的 `ldc` / `ldc_w` 指令：

1. 读取原始字符串文本；
2. 追加一个新的 `CONSTANT_Utf8`；
3. 追加一个新的 `CONSTANT_String`，指向这个新 UTF8；
4. 将当前这条 `ldc` / `ldc_w` 改为指向新的 `CONSTANT_String`。

最终保证：

```text
每个字符串 ldc 使用点 -> 独立 CONSTANT_String -> 独立 CONSTANT_Utf8
```

这是本工具最核心的目标模式。

## 四、关于 ASM 的重要注意事项

不要用普通的：

```text
ASM ClassReader -> ClassNode -> ClassWriter
```

来直接实现完整 `ldc-sites` 模式。

原因：

- ASM `ClassWriter` 会维护自己的符号表；
- 相同字符串常量可能会被 ASM 自动合并；
- 如果给多个 `LdcInsnNode.cst` 设置相同字符串，最终输出时 ASM 可能仍然只生成一个共享的 `CONSTANT_String`；
- 这会破坏“每个 ldc 使用点独立”的目标。

推荐做法：

- ASM 可以用于校验、辅助解析、测试；
- 但不要让 ASM `ClassWriter` 负责最终输出；
- 真正的 class 文件重写应由工具自己完成：
  - 解析 constant pool；
  - 追加常量池项；
  - 重写 Code 属性；
  - 更新长度和 offset。

## 五、建议项目结构

建议独立仓库结构：

```text
jar-string-decoupler/
  README.md
  build.gradle
  settings.gradle

  src/main/java/dev/jarstringdecoupler/
    Main.java

    cli/
      Options.java

    jar/
      JarProcessor.java
      JarEntryCopier.java

    classfile/
      ClassFile.java
      ClassFileParser.java
      ClassFileWriter.java

    constantpool/
      ConstantPool.java
      CpInfo.java
      Utf8CpInfo.java
      StringCpInfo.java
      ClassCpInfo.java
      NameAndTypeCpInfo.java
      RawCpInfo.java

    code/
      CodeAttribute.java
      CodeParser.java
      Instruction.java
      InstructionRewriter.java
      OpcodeTable.java
      OffsetMap.java
      SwitchInstruction.java
      WideInstruction.java

    report/
      RewriteReport.java
      ClassReport.java
      JsonReportWriter.java

    verify/
      AsmVerifier.java

  src/test/java/dev/jarstringdecoupler/
```

## 六、命令行接口

单文件模式：

```bash
java -jar jar-string-decoupler.jar \
  --input input.jar \
  --output output.jar \
  --mode ldc-sites \
  --report report.json \
  --verify
```

目录批处理模式：

```bash
java -jar jar-string-decoupler.jar \
  --input-dir jars-in \
  --output-dir jars-out \
  --mode ldc-sites \
  --include "*.jar" \
  --report report.json
```

建议支持参数：

- `--mode scan|string-constants|ldc-sites`
- `--input path`
- `--output path`
- `--input-dir path`
- `--output-dir path`
- `--include glob`
- `--exclude glob`
- `--include-class glob`
- `--exclude-class glob`
- `--report path`
- `--dry-run`
- `--verify`
- `--reproducible`
- `--fail-on-constant-pool-overflow`
- `--fail-on-unsupported-attribute`
- `--quiet`
- `--verbose`

## 七、JAR 处理规则

对 JAR 中每个 entry：

- 如果不是 `.class`，原样复制；
- 如果是 `.class`，进入 class 解耦流程；
- 保留 entry 名称；
- 保留资源文件；
- 保留 manifest；
- 默认尽量保留时间戳、压缩方式；
- 如果开启 `--reproducible`：
  - 固定时间戳；
  - 使用稳定 entry 顺序；
  - 可选地统一压缩方式。

需要处理：

- 目录 entry；
- stored entry；
- deflated entry；
- 重名 entry；
- 签名 JAR。

签名 JAR 注意事项：

- 如果 JAR 中存在 `META-INF/*.SF`、`*.RSA`、`*.DSA` 等签名文件；
- 修改 class 后签名会失效；
- 工具应输出警告；
- 可以提供显式参数 `--strip-signatures` 来删除签名文件。

## 八、常量池解析要求

至少支持 Java 17 及以前常见常量池类型：

```text
1  Utf8
3  Integer
4  Float
5  Long
6  Double
7  Class
8  String
9  Fieldref
10 Methodref
11 InterfaceMethodref
12 NameAndType
15 MethodHandle
16 MethodType
17 Dynamic
18 InvokeDynamic
19 Module
20 Package
```

重要细节：

- `Long` 和 `Double` 占两个常量池槽位；
- `constant_pool_count` 比最大合法 index 大 1；
- 原本不需要理解的常量可以以 raw bytes 形式保留；
- 必须能追加：
  - `CONSTANT_Utf8`
  - `CONSTANT_String`
- 必须检测常量池溢出：
  - index 必须小于 `65536`；
  - 如果每个字符串 `ldc` 新增两个常量后会超过上限，应 fail 或根据参数跳过该 class。

scan 模式中应统计 UTF8 引用来源：

- `CONSTANT_String.string_index`
- `CONSTANT_Class.name_index`
- `CONSTANT_NameAndType.name_index`
- `CONSTANT_NameAndType.descriptor_index`
- `CONSTANT_MethodType.descriptor_index`
- `CONSTANT_Module.name_index`
- `CONSTANT_Package.name_index`
- 属性名引用；
- 其它可以合理解析出的 UTF8 引用。

## 九、class 文件重写原则

class 文件结构：

```text
u4 magic
u2 minor_version
u2 major_version
u2 constant_pool_count
cp_info constant_pool[constant_pool_count - 1]
u2 access_flags
u2 this_class
u2 super_class
u2 interfaces_count
u2 interfaces[interfaces_count]
u2 fields_count
field_info fields[fields_count]
u2 methods_count
method_info methods[methods_count]
u2 attributes_count
attribute_info attributes[attributes_count]
```

writer 应尽量保守：

- 未受影响的部分尽量原样写回；
- 只替换必要部分；
- 所有重写都必须先做必要性判断，避免无条件膨胀常量池或无意义改变字节码；
- 只在实际发生修改时写出新 class bytes；
- 只替换实际受影响的结构：
  - `constant_pool_count`；
  - constant pool bytes；
  - `string-constants` 模式下修改后的 `CONSTANT_String.string_index`；
  - `ldc-sites` 模式下修改后的 `Code` 属性；
  - 受影响的 attribute length。

## 十、string-constants 模式实现

对每一个 `CONSTANT_String`：

1. 获取旧的 `string_index`；
2. 判断该 `CONSTANT_Utf8` 是否被共享：
   - 是否被两个或更多 `CONSTANT_String` 引用；
   - 是否同时被 `CONSTANT_Class`、`CONSTANT_NameAndType`、属性名、描述符等非字符串结构引用；
3. 如果没有共享，则不修改该 `CONSTANT_String`；
4. 如果存在共享，则读取对应 `CONSTANT_Utf8` 文本；
5. 追加新的 `CONSTANT_Utf8`；
6. 修改该 `CONSTANT_String.string_index` 指向新 UTF8。

不需要修改 method code。

这个模式风险较低，建议优先实现。它必须避免无条件复制已经独占的 UTF8。

## 十一、ldc-sites 模式实现

对每个方法的 `Code` 属性：

1. 解析 bytecode 指令；
2. 找到：
   - opcode `0x12`：`ldc`
   - opcode `0x13`：`ldc_w`
3. 如果该指令引用的是 `CONSTANT_String`：
   - 获取字符串文本；
   - 追加新的 `CONSTANT_Utf8`；
   - 追加新的 `CONSTANT_String`；
   - 将该指令改为引用新的 `CONSTANT_String`。

建议将所有被改写的字符串加载指令统一写成 `ldc_w`。

原因：

   - 新常量池 index 可能大于 255；
   - `ldc` 只能引用 1 字节 index；
   - `ldc_w` 可以引用 2 字节 index；
   - 当新 `CONSTANT_String` index 大于 255 时，必须写成 `ldc_w`。

代价：

- 原本的 `ldc` 长度为 2 字节；
- `ldc_w` 长度为 3 字节；
- 因此 method code 长度可能增加；
- 必须更新所有相关 offset。

注意：

- 不应无条件把所有字符串 `ldc` 改成 `ldc_w`；
- 如果新 index 小于等于 255，且原指令是 `ldc`，可以继续使用 `ldc`；
- 只有当 index 范围要求、或其它必要条件要求改变指令长度时，才扩大为 `ldc_w`。

## 十二、Code 重写要求

由于 `ldc` 可能变成 `ldc_w`，指令长度会变化，因此不能简单原地改 operand。

建议两遍重写。

### 第一遍

解析旧指令，记录：

- old offset；
- opcode；
- operands；
- old length；
- new length；
- branch target；
- switch target；
- 是否为字符串 `ldc` 使用点；
- 如果需要改写，分配的新 `CONSTANT_String` index。

然后构建：

```text
old offset -> new offset
```

映射表。

### 第二遍

重新写出新 code：

- 普通指令照搬或重新编码；
- 字符串 `ldc` / `ldc_w` 写成：

```text
ldc_w newIndex
```

- branch offset 根据新 offset 重新计算；
- `tableswitch` / `lookupswitch` 根据新 padding 和新 target 重新计算；
- `wide` 指令正确保留或重新编码。

## 十三、需要支持的字节码特殊情况

必须有完整 opcode 长度表。

重点特殊指令：

- `tableswitch`
  - opcode 后按 4 字节对齐；
  - 包含 default offset；
  - 包含 low / high；
  - 包含多个 jump offset。
- `lookupswitch`
  - opcode 后按 4 字节对齐；
  - 包含 default offset；
  - 包含 npairs；
  - 包含 match-offset pair。
- `wide`
  - 会改变后续 load/store/iinc 指令 operand 长度。
- `goto_w`
- `jsr_w`
- 普通 16-bit branch：
  - `ifeq`
  - `ifne`
  - `iflt`
  - `ifge`
  - `ifgt`
  - `ifle`
  - `if_icmp*`
  - `if_acmp*`
  - `goto`
  - `jsr`
  - `ifnull`
  - `ifnonnull`

如果重算后 16-bit branch offset 超出范围：

- `goto` 可以升级成 `goto_w`；
- 条件分支没有 wide 形式，初版可以直接 fail；
- 因为本工具通常只是给部分 `ldc` 每处增加 1 字节，普通方法中触发条件分支溢出的概率很低。

## 十四、Code 属性更新

重写 code 后需要更新：

- `code_length`；
- 外层 `Code` attribute 的 `attribute_length`；
- exception table 中的：
  - `start_pc`
  - `end_pc`
  - `handler_pc`

还要更新 Code 子属性中记录 bytecode offset 的内容。

必须支持：

- `LineNumberTable`
  - `start_pc`
- `LocalVariableTable`
  - `start_pc`
  - `length`
- `LocalVariableTypeTable`
  - `start_pc`
  - `length`
- `StackMapTable`

## 十五、StackMapTable 处理

Java 6+ class 文件通常包含 `StackMapTable`，这个属性对 verifier 很重要。

它不是直接存 absolute offset，而是用 `offset_delta`。

处理方式：

1. 解码所有 frame；
2. 还原每个 frame 对应的旧 absolute bytecode offset；
3. 用 `old offset -> new offset` 映射得到新 offset；
4. 重新计算 `offset_delta`；
5. 重新编码 frame。

需要支持 frame 类型：

- `same_frame`
- `same_locals_1_stack_item_frame`
- `same_locals_1_stack_item_frame_extended`
- `chop_frame`
- `same_frame_extended`
- `append_frame`
- `full_frame`

`verification_type_info` 中如果引用 Object class 的 constant-pool index，通常无需修改，因为本工具只追加常量，不改变旧 index。

## 十六、类型注解等复杂属性

以下 Code 内属性可能包含 bytecode offset：

- `RuntimeVisibleTypeAnnotations`
- `RuntimeInvisibleTypeAnnotations`

初版可以选择：

- 正确解析并更新；
- 或者检测到后 fail；
- 或者在非严格模式下跳过该 class 并报告。

建议默认：

```text
检测到暂不支持的 offset-bearing attribute -> fail 或 skip，不能静默生成可能错误的 class。
```

## 十七、验证

工具应支持 `--verify`。

验证方式：

- 确认输出 class 仍以 `CAFEBABE` 开头；
- 重新解析输出 constant pool；
- 用 ASM `ClassReader` 读取输出 class；
- 可选使用 ASM `CheckClassAdapter.verify`。

如果验证失败：

- 默认 fail；
- 或根据参数跳过该 class；
- 必须在 report 中明确记录。

## 十八、报告格式

建议输出 JSON report：

```json
{
  "input": "input.jar",
  "output": "output.jar",
  "mode": "ldc-sites",
  "classesProcessed": 1234,
  "classesModified": 567,
  "stringLdcSites": 8901,
  "newUtf8Constants": 8901,
  "newStringConstants": 8901,
  "warnings": [],
  "classes": [
    {
      "path": "com/example/Foo.class",
      "modified": true,
      "majorVersion": 52,
      "constantPoolCountBefore": 200,
      "constantPoolCountAfter": 240,
      "stringLdcSites": 20,
      "ldcToLdcWConversions": 12,
      "newUtf8Constants": 20,
      "newStringConstants": 20,
      "warnings": []
    }
  ]
}
```

## 十九、测试用例

建议准备编译后的 fixture class，并配合 `javap -v -c` 验证。

测试场景：

1. 重复字符串字面量：

```java
System.out.println("abc");
System.out.println("abc");
```

验证：

- 解耦前可能两个 `ldc` 指向同一个 `CONSTANT_String`；
- `ldc-sites` 后每个 `ldc` 指向独立 `CONSTANT_String -> CONSTANT_Utf8`。

2. 字符串和元数据共享 UTF8：

- 字段名、方法名或类名与字符串字面量相同；
- 解耦后字符串 UTF8 与元数据 UTF8 分离。

3. 多个 `CONSTANT_String` 共享同一个 UTF8：

- 可以手工构造 class，或找 javac 生成样本；
- `string-constants` 后每个 `CONSTANT_String` 指向独立 UTF8。

4. 包含 `tableswitch` 的方法。

5. 包含 `lookupswitch` 的方法。

6. 包含普通 branch 的方法。

7. 包含 try/catch exception table 的方法。

8. 包含 `LineNumberTable`、`LocalVariableTable` 的方法。

9. 包含 `StackMapTable` 的方法。

10. 包含 `Long` / `Double` 双槽常量。

11. 常量池接近上限或溢出的 class。

12. 非 class 资源复制不变。

13. 签名 JAR 警告。

行为测试：

- 原始 class 和转换后 class 执行结果一致；
- 对输出结果运行 `javap -v -c`；
- 检查每个字符串 `ldc_w` 是否指向不同 `CONSTANT_String`。

## 二十、实现里程碑

### Milestone 1：扫描和常量池层

- CLI 骨架；
- JAR 复制框架；
- class parser；
- constant pool parser/writer；
- `scan` 模式；
- `string-constants` 模式；
- A/B 层解耦测试。

### Milestone 2：基础 ldc-sites

- 解析普通固定长度指令；
- 重写字符串 `ldc` / `ldc_w` 为 `ldc_w`；
- 更新 `code_length` 和 `Code.attribute_length`；
- 先支持没有 branch、switch、StackMapTable 的简单方法；
- 用重复字符串 fixture 测试。

### Milestone 3：完整 code offset 重写

- 完整 opcode 表；
- branch offset 重算；
- `tableswitch`；
- `lookupswitch`；
- `wide`；
- exception table 更新；
- `LineNumberTable`；
- `LocalVariableTable`；
- `LocalVariableTypeTable`。

### Milestone 4：StackMapTable

- 解码 frame；
- old absolute offset -> new absolute offset；
- 重新计算 `offset_delta`；
- 重新编码；
- 用 ASM verifier 验证。

### Milestone 5：生产化

- JSON report；
- include/exclude 过滤；
- reproducible jar；
- 签名 JAR 警告/移除选项；
- 大型 JAR 性能测试；
- README 和示例。

## 二十一、实现建议

- 工具本身建议使用 Java 17+；
- 但需要支持处理旧版本和新版本 class 文件；
- ASM 只用于验证和辅助，不用于 `ldc-sites` 的最终输出；
- class 文件写回应尽量保守；
- 所有重写都必须按需执行，已经独占且满足不变量的常量或指令不应被改写；
- 不支持的复杂结构必须显式 fail 或 skip，不能静默生成错误 class；
- 必须报告常量池增长；
- 必须提供 `scan` 和 `dry-run`。

## 二十二、最终目标总结

`ldc-sites` 模式的最终保证：

```text
对于每一个加载字符串的 ldc / ldc_w 指令：
  该指令引用一个独立的 CONSTANT_String；
  该 CONSTANT_String 引用一个独立的 CONSTANT_Utf8；
  没有其它字符串使用点或非字符串元数据共享这个 UTF8。
```

这个工具完成后，后续翻译/提取系统可以更安全地把每个字符串加载点视作一个独立可编辑单元。
