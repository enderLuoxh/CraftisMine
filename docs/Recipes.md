# 配方表与组件隔离

CraftisMine 的配方写在**自定义产物物品**的 YAML 里。物品启用时注册它声明的配方；省略 `recipe` 就不注册。旧版无序写法完全兼容。

## 1. 引用与匹配规则

- `minecraft:<material>`：Paper `Material` 枚举名的小写形式，指**没有任何额外组件**的原版物品，例如 `minecraft:sugar`、`minecraft:leather`。
- `craftismine:<id>`：必须是在 `items/` 中存在的自定义物品，实际物品为 `Items.build` 产出的完整 `ItemStack`（PDC 身份、名称、`item_model` 全部在内）。

所有材料都用 `RecipeChoice.exactChoice(...)` 注册。匹配比较的是**完整物品身份与数据组件**，不是底材、名称或模型：

- 配方要 `craftismine:magic_sugar` 时，普通糖不匹配；带有额外耐久、附魔、改名或自定义数据的糖同样不匹配。
- 配方要 `minecraft:paper` 时，任何带额外组件的纸（包括本插件或其他插件做的纸）都不匹配。
- 配方只读取数量以外的数据；重复的列表项或图案位置表示需要多个同样的物品。

## 2. 无序配方（`type` 缺省或 `type: shapeless`）

```yaml
recipe:
  key: craftismine:paper_note_from_paper
  type: shapeless
  ingredients:
    - minecraft:paper
    - minecraft:paper
    - minecraft:redstone
  count: 1
```

- `ingredients` 为 1–9 项精确材料引用；重复项表示数量。
- `count` 可省略，默认 `1`，范围 1–64，且不能超过产物的最大堆叠数。

旧版两字段写法省略 `type` 与 `count` 即可，含义相同。

## 3. 有序配方（`type: shaped`）

```yaml
recipe:
  key: craftismine:magic_candy_shaped
  type: shaped
  pattern:
    - " S "
    - "SRS"
    - " S "
  ingredients:
    S: craftismine:magic_sugar
    R: minecraft:redstone
  count: 2
```

- `pattern` 是 1–3 行、每行 1–3 个字符的矩形；空格表示空位。
- `ingredients` 把图案中的**单个非空格字符**映射到材料引用。图案中出现的字符必须有映射，映射中的字符也必须至少出现一次。
- 同一字符可重复出现（需要多个同类材料）；图案可放在 3×3 合成格的任意有效位置（与原版有序配方一致）。
- `count` 同上，默认 `1`，范围 1–64 且不超过产物最大堆叠数。
- 一个物品最多声明一条配方；`key` 必须匹配 `craftismine:[a-z0-9_./-]+` 并在所有物品间唯一。

## 4. 校验与冲突

`check`、`reload` 在替换运行中快照前统一校验；失败时保留原配置与原配方。

- 配方引用的自定义物品必须存在；启用中的配方要求其自定义原料与产物（产物总是自身）都已启用。禁用物品的配方仍参与语法、引用和冲突检查。
- 禁止自引和重复 `key`。有序配方按实际材料和图案判重，忽略外围空格、符号命名和左右镜像；相同材料摆成不同图案可以注册。无序配方不能和任何使用相同材料及数量的配方同时注册，因为它不限制摆放方式。
- 配方 `key` 不能与 Bukkit 中已有的其他配方（包括数据包/其他插件）冲突。
- 管理员仍需自行检查与其他插件同形但不共享 `key` 的配方、跨插件间接循环及经济平衡。
- 重载失败、原生注册失败时会清掉已加的半成品并尽力恢复旧配方；Bukkit 不提供跨插件事务，异常后请对照服务端日志和配置。

## 5. 为什么原版配方不会“串用”

Paper 26.3 的 `RecipeManager` 优先选择运行时添加的配方（`runtimeAddedRecipe`）。因此：

- 当合成格同时满足 CraftisMine 配方和某个原版/数据包配方时，CraftisMine 配方胜出。例：用 5 个 `craftismine:custom_leather` 摆出皮革帽图案，得到自定义帽而不是原版皮革帽；同样图案用普通皮革仍然得到原版皮革帽。
- 合成格没有匹配任何 CraftisMine 配方、却匹配了原版配方且含本插件自定义物品时，`PrepareItemCraftEvent` 清空结果，`CraftItemEvent` 再次取消点击作为兜底。

`RecipeIsolation` 还会在以下原版配方入口拦截含有 CraftisMine 物品的输入（清空/取消结果）：

| 入口 | 处理 |
|---|---|
| 工作台、玩家 2×2 合成 | 清空非 CraftisMine 配方的结果，并取消点击兜底 |
| 合成器方块（Crafter） | 非 CraftisMine 配方取消 |
| 铁砧、砂轮、锻造台、切石机、制图台、织布机 | 清空 `PrepareResultEvent` 结果（`PrepareAnvilEvent` 等共用同一事件处理器） |
| 熔炉、高炉、烟熏炉 | 拦截自定义输入的熔炼与自定义燃料的消耗 |
| 营火 | 玩家不能把受保护物品放上营火；已在营火中的受保护物品到时原样掉落，不占住格位 |
| 酿造台 | 任意药水槽或原料槽含 CraftisMine 物品时取消 `BrewEvent`；也不会消耗受保护的酿造燃料 |

保护范围按 CraftisMine PDC 标记判断：已识别物品、旧版本/已下架物品只要仍带 `craftismine:id` 或 `craftismine:revision` 也会被拦下。**不属于本插件 PDC 体系的第三方物品（例如 CraftEngine 物品）不在保护范围内**；它们也不会满足 CraftisMine 的自定义材料引用。

未接管：堆肥、附魔、村民交易以及物品被当作方块/容器等非配方用途。原版配方书可能仍显示使用基础底材的原版配方；点击后即使把自定义物品放上合成格，结果也会被清空。

## 6. 热重载与排查

- `/craftismine check`：校验候选配置与冲突，不替换运行状态。
- `/craftismine reload`：校验并替换物品与配方，清理旧配方并重新注册。
- `/craftismine recipes`：列出当前已注册配方及其形态与产物。
- `/craftismine list`：列出当前启用物品 ID。
- 全部命令需要 `craftismine.admin`（默认 OP）；`give` 还额外需要显式授予的 `craftismine.demo`。

示例见 `src/main/resources/items/cap.yml`（有序、禁用）以及本文件中的糖/糖果示例。
