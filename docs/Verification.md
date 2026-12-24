# CraftisMine 验证记录

## 0.5 验证记录

日期：2026-12-24。环境：Windows 11、JDK 25、Gradle 9.5.1 wrapper、Paper 26.3 build 273 测试服。

- `gradlew.bat build --console=plain`：成功；`Regression` 新增 `drops` 配置断言：`chance`/`unenchanted_chance` 0–1、`count` 1–64 范围、`only_player_kill` 默认 false、未知/禁用物品引用、非法 entity、空 drops 列表、未知 LevelBasedValue 类型和非法 `enchanted_chance` 都会被拒绝；同时断言 `linear` 的抢夺等级求值（0.35/0.36/0.37）。
- `verify.ps1`：使用 Paper 26.3 依赖在内存编译并运行 0.5 回归通过。
- 测试服 `drops/zombie.yml` 加载成功：`minecraft:zombie` 的 `craftismine:alice_halo`（chance 0.5，仅玩家击杀）与 `craftismine:arcane_sugar`（chance 0.25，count 2）。
- 服务端探针构造并派发 60 次 `EntityDeathEvent`（无玩家 killer）：`only_player_kill=true` 的 `alice_halo` 不产生掉落；默认仅按概率的 `arcane_sugar` 成功进入 `event.getDrops()`，掉落物经 `api.identify` 仍识别为对应定义；确认事件监听已注册且未取消事件时正常追加。
- 掉落物由 `api.create(id)`/`Items.build(definition)` 生成，完整保留物品定义的全部 `components`。
- 抢夺加成采用原版战利品表 `random_chance_with_enchanted_bonus` 语义：无抢夺用 `unenchanted_chance`，击杀者主手 `minecraft:looting` 等级≥1 时用 `enchanted_chance` 的 LevelBasedValue 求值；支持 constant/linear/lookup/clamped/exponent/levels_squared/fraction；`only_player_kill` 需要真实玩家击杀。
- 命令 Tab 补全：动作列表按权限/是否玩家过滤；`give` 补全已启用物品 ID；`why` 补全 trigger 名称；`Regression` 对权限过滤与补全结果做了断言。

## 0.4 验证记录

日期：2026-12-24。环境：Windows 11、JDK 25、Gradle 9.5.1 wrapper、Paper 26.3 build 273 测试服（CraftEngine 26.11、Geyser 2.12.1、floodgate 2.2.5）。

- `gradlew.bat build --console=plain`：成功；离线回归重写为 0.4 的配置/配方解析与校验断言，源码边界检查通过。
- `verify.ps1`：使用 Paper 26.3 服务端依赖在内存编译并运行 0.4 `Regression` 通过。
- 结构：`items/` 与 `recipes/{crafting,stonecutting,furnace,smithing,brewing}` 完全分离；测试服写入 17 个物品定义和 11 条配方，覆盖 2 个合成台、1 个切石机、4 个烹饪站点、1 个锻造台和 3 个酿造台配方；同一个输出可以有多个配方。
- 物品：`definition.material + components` 通过原版 ItemStack codec 构建；示例物品使用 `minecraft:item_model`、`minecraft:custom_name`、`minecraft:equippable`、`minecraft:enchantment_glint_override`、`minecraft:potion_contents` 等组件，未写入旧 PDC/revision。`api.identify` 对定义物品返回对应定义，普通底材不识别。
- 配方：`raw[].components` 使用原版 `DataComponentPredicate` codec；包含 `potion_contents.effects.contains` 的酿酒输入谓词成功匹配带自定义效果的药水，普通药水不匹配；`minecraft:` 原料与 `craftismine:` 定义引用均按约定匹配。
- 输出组件：`result.components` 的 `enchantment_glint_override`、`unbreakable` 在合成、锻造结果中可见；酿造 `output.components` 的 glint 直接出现在产物；锻造 `copyDataComponents=true` 验证了 base 的 glint 被复制、result 的 `unbreakable` 叠加并保留定义的 `custom_name`。
- NMS 配方选择：熔炉/高炉/烟熏炉/营火、切石机、酿造台、锻造台均选中 `craftismine:...` 配方（`ensurePriority` 包含 `STONECUTTING`）；合成台有序/无序查询同样选中新配方。
- 0.4 的旧 YAML 内嵌 recipe 写法按新配置解析器会被拒绝，确认不做静默迁移。
- 回归修正：不写 `components` 的 `minecraft:` 原料改为 `exactChoice` 纯原版物品（此前按底材谓词匹配，导致自定义星尘和原版萤石粉同为 `GLOWSTONE_DUST` 时星尘误命中 hoshino 光环配方并触发酿造台缓存串方）；更新后 `hoshino` 的萤石粉原料不再匹配星尘，星尘走 `lunar_splash` 配方。

## 0.3 验证记录

日期：2026-12-24。环境：Windows 11、JDK 25、Paper 26.3 测试服（CraftEngine 26.11、Geyser 2.12.1、floodgate 2.2.5 同时安装）。

- `gradlew.bat clean build --console=plain`：成功；`Regression` 的源码边界检查与全部离线断言通过。
- `verify.ps1`：使用 Paper 26.3 服务端依赖在内存编译 38 个类并运行回归通过（构建版本 273）。
- 真实 Paper 测试服配置（仅测试服 `plugins/CraftisMine/items/`，不随插件提交）覆盖合成台有序/无序、酿造台、锻造台、熔炉、高炉、烟熏炉、营火配方，`check` 与 `reload` 均通过。
- 运行时验证：酿造/锻造/三种炉与营火的 NMS 配方查询在 `ensurePriority()` 之后均优先命中本插件配方；`BlockCookEvent`、`BrewEvent`、`PrepareSmithingEvent`、`SmithItemEvent` 的放行/拦截断言通过；熔炉、高炉、烟熏炉与酿造台的真实方块正反例通过（含精确材料与受保护产物反例）。
- 基岩端：通过 CraftEngine 同名代理物品提供 `equippable`（`head`、无 `asset_id`）和 `archive_halo_re` 三维头部模型，Geyser 注册了对应的 9 个自定义物品与 `_view_head` attachable；Java 端由 CraftisMine 物品自己的 PDC 与 equippable 组件提供穿戴。用户在 Java 与基岩客户端确认配方合成与头盔显示正常。
- 材质与测试用物品/配方、CraftEngine 配置均为测试服数据，没有硬编码进插件，也不包含在本次提交中。

## 0.2 验证记录

日期：2026-12-17。环境：Windows 11、JDK 25.0.1（Zulu）、Gradle 9.5.1 wrapper、Paper 26.3 build 277（stable）。

## 离线与构建

- `gradlew.bat clean build --console=plain`：成功；产出 `build/libs/CraftisMine.jar`（插件版本 0.2.0）。
- `verify.ps1 -Jdk <JDK25> -PaperHome <Paper 26.3 server>`：成功；内存编译 31 个类并运行 `Regression` 全部断言。
- `Regression` 覆盖：源码分层/原版组件禁用扫描；样例 YAML；有序配方展平、数量范围、非法图案/字符/引用、自引、同材料冲突；阈值/ID/配方冲突回滚；PDC/旧版身份；区域 Gate/会话撤销；事件去重与权限函数；服务注册/注销与过期 API。

## 本地 Paper 26.3 烟测

测试物品（写入测试服 `plugins/CraftisMine/items/`）：

- `craftismine:magic_sugar`：`SUGAR` 底材的自定义物品，无配方。
- `craftismine:magic_candy`：有序配方 ` S / SRS / S`（`S=craftismine:magic_sugar`，`R=minecraft:redstone`），产物数量 2。
- `craftismine:custom_leather`：`LEATHER` 底材的自定义物品。
- `craftismine:magic_cap`：有序配方 `LLL / L L`（`L=craftismine:custom_leather`），与原版皮革帽图案相同。
- `craftismine:custom_paper` 与 `craftismine:paper_note`：后者为无序配方，只接受 `minecraft:paper`（无额外组件）。

通过 RCON 与测试插件验证了 32 项断言：

1. `/craftismine reload` 成功加载 6 个启用物品；`/craftismine list` 与 `/craftismine recipes` 输出正确（含 3 个配方及形态/产物数量）。
2. `CraftisMine.create` / `identify` 产出并识别带 PDC 的完整 ItemStack；普通糖/皮革/纸均不被识别。
3. 配方结果保留物品组件与数量（糖果为 2 个、其余为 1 个）。
4. 用真实 `Server.getCraftingRecipe(ItemStack[], World)` 查询：
   - 5 个自定义糖 + 红石摆成糖果图案 → 选中 `craftismine:magic_candy_shaped`；
   - 同样图案换普通糖 → 无配方结果（不会产出糖果）；
   - 5 个自定义皮革摆成皮革帽图案 → 选中 `craftismine:magic_cap_shaped`（运行时配方优先于原版 `minecraft:leather_helmet`）；
   - 同样图案换普通皮革 → 仍为 `minecraft:leather_helmet`；
   - 单张自定义纸不满足 `paper_note` 的 `minecraft:paper` 材料；单张普通纸仍可合成 `paper_note`。
5. 通过 `PluginManager.callEvent` 派发真实 Paper 事件（使用代理合成格/容器视图）：
   - `PrepareItemCraftEvent` 在非本插件配方且含自定义物品时清空结果；本插件配方或纯普通物品时不清空。
   - `CraftItemEvent` 同上，作为取消点击的兜底。
   - `PrepareAnvilEvent` 经由共享的 `PrepareResultEvent` 监听器清空含自定义物品的结果。
   - `PrepareResultEvent`（切石机）清空含自定义物品的结果。
   - `BlockCookEvent`（熔炉/营火）取消自定义来源的熔炼，普通来源不受影响。
   - `BrewEvent` 取消含自定义原料的酿造，普通原料不受影响。
   - `CrafterCraftEvent` 取消非本插件配方且含自定义输入的制作，本插件配方不受影响。
6. 回滚：把 `magic_cap` 的 `count` 改为 2（超过头盔最大堆叠）后 `/craftismine reload` 报错且旧物品/旧配方仍可用（再次运行测试插件断言全部通过）；恢复配置后 reload 正常。

## 未在本次环境验证

- 真实玩家客户端操作（鼠标拿取、Shift 批量合成、配方书 UI 展示）。
- DogCore / 战域提供者在真实服务端的联调。
- 客户端资源包、Geyser 基岩端素材与交互。
- 与 CraftEngine 等其他自定义物品插件的组合；本版本不把 CraftEngine 物品纳入 PDC 保护，也不依赖 CraftEngine。
- 正式服部署与合并到 main。

## 配方隔离复审补丁

- 使用 JDK 25 和现有 Paper 26.3 测试目录的依赖执行 `verify.ps1`，内存编译 32 个类，回归测试通过；本次没有启动服务器或安装插件。
- 新断言覆盖有序配方同材料不同图案、带边缘空格的镜像冲突、与无序配方重叠，以及双手营火交互、营火原样退料和熔炉/酿造燃料保护。事件测试使用 Paper 事件类与测试替身，不等同于真实方块或客户端联调。
