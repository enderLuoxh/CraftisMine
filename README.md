# CraftisMine 0.2

大黑狗 Paper 26.3 自定义物品与严格配方框架。插件名 CraftisMine，Gradle 的 jar 任务固定输出 `build/libs/CraftisMine.jar`。本版本已通过 Gradle 构建、离线回归与 Paper 26.3 build 277 本地烟测，尚未在正式服部署。

## 管理员入口

首次启用才会在插件数据目录创建 items/ 并投放三份关闭的示例。目录已存在时请自行合并更新。每个 .yml 一个物品，UTF-8，文件名不参与身份。全部未启用时注册表为空。没有自动发放、实体数值加成或脚本；配方由物品配置显式声明。

1. 在 src/main/resources/items 中按用途参考 cap.yml（头槽，带一条有序配方）、hand.yml（主手命中）或 token.yml（普通物品）。新增独立文件，使用从未占用的 craftismine:小写英文标识。ID 发布后保持稳定。
2. schema 固定为 1。revision 为正整数，改变它会让旧 PDC 版号失配，发布前另行规划兼容。material 用 Paper 枚举名，display 为纯文本。slot 支持 HEAD、CHEST、LEGS、FEET、HAND、OFF_HAND、NONE。头胸腿脚使用对应原版装备。普通物品用 NONE 和空 effects。
3. 填好 java_model 和 bedrock_id，按 [双端素材](docs/Assets.md) 另行验收。enabled 默认填 false，确认后再启用。关闭的配置也参加语法、ID、引用和阈值检查。实际 ItemStack 构造与原生槽位匹配仅对开启项检查。
4. 每件最多配置一种演示效果。wear_cue 仅用于护甲槽，threshold 为最低饥饿值 0–20，符合条件时只给本人显示独立 BossBar。hit_cue 限 HAND，threshold 为最低最终伤害点 1–100，近战命中只发一次动作栏提示。阈值取整数且含等号。未提供 DogCore 服务时两者都不触发。
5. 可选配方声明在产物物品的 `recipe` 字段中，省略就不注册。支持无序与有序、1–9 个精确材料以及 1–64 的输出数量；旧版 `key + ingredients` 无序写法保持不变。启用配方要求产物的自定义原料已启用；禁用配方也参加语法、引用和冲突检查。禁止自引、重复键、同材料组合。完整字段、精确匹配与隔离语义见 [配方表与组件隔离](docs/Recipes.md)。

```yaml
recipe:
  key: craftismine:cap_test
  type: shaped
  pattern:
    - " A "
    - "ABA"
    - " A "
  ingredients:
    A: minecraft:leather
    B: craftismine:token
  count: 1
```

旧版无序示例：

```yaml
recipe:
  key: craftismine:token_from_paper
  ingredients:
    - minecraft:paper
    - minecraft:redstone
```

### 组件隔离

- CraftisMine 配方使用 `RecipeChoice.exactChoice`：`craftismine:magic_sugar` 不能用普通糖代替；要求 `minecraft:paper` 的配方也不会接受带额外组件的纸。
- Paper 优先选择运行时添加的配方，因此合成格同时满足 CraftisMine 配方与原版/数据包配方时，得到 CraftisMine 配方产物。
- 带了 CraftisMine PDC 的已定义（以及旧版本/已下架）物品不会参与任何非 CraftisMine 原版配方：工作台/2×2、合成器、铁砧、砂轮、锻造台、切石机、制图台、织布机、熔炉/高炉/烟熏炉/营火和酿造台均被拦截。实现见 `RecipeIsolation`。
- 不保护没有 CraftisMine PDC 的第三方物品（例如 CraftEngine 物品）；不限制燃料、堆肥、附魔、交易等非配方用途。细节与限制以 [docs/Recipes.md](docs/Recipes.md) 为准。

### 运维命令

全部要求 craftismine.admin（默认 op）。`/craftismine give` 还要求显式授予 craftismine.demo（默认 false），且只向本人给一个已启用的样品。

- `/craftismine check`：只读取候选配置和检查冲突（含配方键和已注册配方冲突），不替换运行状态。
- `/craftismine reload`：校验后替换快照并重新注册配方；失败保留原表。
- `/craftismine list`：列出当前启用 ID。
- `/craftismine recipes`：列出当前已注册配方、形态与产物数量。
- `/craftismine inspect`：查看主手身份。
- `/craftismine why [trigger]`：查看当前触发器的区域策略。

首次失败保留空表；`reload` 失败保留原表。原生配方注册失败时尝试回滚，Bukkit 不提供跨插件事务，异常后请核对服务端日志和配方。

## 开发与验证

- src/main/java/cn/craftismine/api 提供公共契约，rules 负责定义与配方校验、身份、区域与效果生命周期，paper 负责 Paper 事件、注册、配方、隔离、命令和物品读写。依赖从 paper 指向 rules 与 api，rules 只依赖 api 和 JDK。
- src/test/java 下有离线回归和可编译的 [DogCore 接入示例](src/test/java/cn/craftismine/example/DogIntegration.java)。见 [API 约定](docs/Integration.md)、[配方表与组件隔离](docs/Recipes.md)、[0.2 验证记录](docs/Verification.md) 和 [协作与验收](CONTRIBUTING.md)。
- 本地使用 JDK 25，项目带 Gradle 9.5.1 wrapper：
  - `./gradlew build`（Windows：`gradlew.bat build`）产出 `build/libs/CraftisMine.jar`，并运行 `regression` 离线断言。
  - `./verify.ps1 -Jdk <JDK25> -PaperHome <PaperServer目录>` 读取该目录 `paper.jar` 的 `META-INF/libraries.list`，通过 Java 源码启动器在内存编译并运行断言，不启动服务、不落盘 class 或 JAR；接受任意 Paper 26.3 稳定构建。
- `build.gradle.kts` 只编译引用 Paper API 26.3.build.277-stable、Brigadier 与 SnakeYAML，不捆绑 DogCore、CE 或 Geyser。
- 0.2 已补充有序配方、输出数量、`/craftismine recipes` 以及 `RecipeIsolation` 原版配方隔离。验证覆盖：离线回归（配方结构/冲突/数量）、Paper 26.3 构建与真实服务端命令加载、运行时配方对原版配方的优先匹配、`exactChoice` 对自定义/普通物品的区分，以及隔离事件分发（工作台、合成器、铁砧/切石机、熔炼、酿造）。
