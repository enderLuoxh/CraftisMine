# CraftisMine 0.1

大黑狗 Paper 自定义物品框架。当前仅源码。插件名 CraftisMine，将来 Gradle 的 jar 任务固定输出 CraftisMine.jar。本轮不执行打包、部署或远程提交。

## 管理员入口

首次启用才会在插件数据目录创建 items/ 并投放三份关闭的示例。目录已存在时请自行合并更新。每个 .yml 一个物品，UTF-8，文件名不参与身份。全部未启用时注册表为空。没有自动发放、正式配方、实体数值加成或脚本。

1. 在 src/main/resources/items 中按用途参考 cap.yml（头槽）、hand.yml（主手命中）或 token.yml（普通物品）。新增独立文件，使用从未占用的 craftismine:小写英文标识。ID 发布后保持稳定。
2. schema 固定为 1。revision 为正整数，改变它会让旧 PDC 版号失配，发布前另行规划兼容。material 用 Paper 枚举名，display 为纯文本。slot 支持 HEAD、CHEST、LEGS、FEET、HAND、OFF_HAND、NONE。头胸腿脚使用对应原版装备。普通物品用 NONE 和空 effects。
3. 填好 java_model 和 bedrock_id，按 [双端素材](docs/Assets.md) 另行验收。enabled 默认填 false，确认后再启用。关闭的配置也参加语法、ID、引用和阈值检查。实际 ItemStack 构造与原生槽位匹配仅对开启项检查。
4. 每件最多配置一种演示效果。wear_cue 仅用于护甲槽，threshold 为最低饥饿值 0–20，符合条件时只给本人显示独立 BossBar。hit_cue 限 HAND，threshold 为最低最终伤害点 1–100，近战命中只发一次动作栏提示。阈值取整数且含等号。未提供 DogCore 服务时两者都不触发。
5. 可选无序配方如下。省略整个 recipe 就不会注册。使用 1–9 个精确材料，重复列表项代表数量。引用的自定义物品必须存在，启用配方需要已启用的原料。禁止自引、重复键、同材料组合。管理员另查其他插件同形配方、间接循环及经济平衡。

```yaml
recipe:
  key: craftismine:cap_test
  ingredients:
    - minecraft:leather
    - craftismine:token
```

### 运维命令

全部要求 craftismine.admin（默认 op）。/craftismine check 仅读取候选配置和检查冲突，reload 校验后替换快照，list 列当前启用 ID。首次失败保留空表，重载配置失败保留原表。原生配方注册失败时尝试回滚，Bukkit 不提供跨插件事务，异常后请核对服务端日志和配方。

玩家可用 /craftismine inspect 看主手身份，用 /craftismine why HIT 或 why PASSIVE 排查区域策略。/craftismine give craftismine:cap 只向本人给一个已启用的样品，还需要显式授权 craftismine.demo（默认 false）。识别成功与区域放行分别检查。

## 开发与验证

- src/main/java/cn/craftismine/api 提供公共契约，rules 负责定义校验、身份、区域与效果生命周期，paper 负责 Paper 事件、注册、配方、命令和物品读写。依赖从 paper 指向 rules 与 api，rules 只依赖 api 和 JDK。
- src/test/java 下有离线回归和可编译的 [DogCore 接入示例](src/test/java/cn/craftismine/example/DogIntegration.java)。见 [API 约定](docs/Integration.md) 和 [协作与验收](CONTRIBUTING.md)。
- 本地使用 JDK 25，JAVA_HOME 指向该 JDK，项目旁有 PaperGeyserSurvival 的 paper.jar 和已解析的 libraries。项目根 PowerShell 运行 `./verify.ps1`，也可传 `-Jdk $env:JAVA_HOME -PaperHome ../PaperGeyserSurvival`。只读取 Paper 26.3 build 273 清单中的依赖，通过 Java 源码启动器在内存编译并运行断言，不启动服务、不落盘 class 或 JAR。
- build.gradle.kts 为后续协作预留，Gradle 依赖解析和打包均未验证。只编译引用 Paper、Brigadier 和 SnakeYAML，不捆绑 DogCore、CE 或 Geyser。
