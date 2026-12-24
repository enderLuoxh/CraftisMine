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

## 4. 酿造台（`type: brewing`）

```yaml
recipe:
  key: craftismine:lunar_splash_brew
  type: brewing
  input: craftismine:base_potion
  ingredient: craftismine:arcane_dust
  count: 1
```

- `input` 是药水槽的精确物品，其底材必须是 `POTION`、`SPLASH_POTION` 或 `LINGERING_POTION`（可以是原版或自定义物品）。
- `ingredient` 是原料槽的精确物品。
- 产物可以是任意已启用物品，不要求仍是药水；`count` 默认 `1`，不能超过产物最大堆叠。
- 每条酿造配方使用一对 `(input, ingredient)`，在所有酿造配方间必须唯一。
- 只允许 `key`、`type`、`input`、`ingredient`、`count` 字段。

## 5. 锻造台（`type: smithing`）

```yaml
recipe:
  key: craftismine:mika_halo_smith
  type: smithing
  template: craftismine:star_template
  base: craftismine:starlight_blade_base
  addition: craftismine:star_core
  count: 1
```

- `template`、`base`、`addition` 分别对应锻造台的模板槽、基础槽、附加槽，均为精确材料。
- 三个槽位同时匹配才会命中，三元组在所有锻造配方间必须唯一。
- 使用 `SmithingTransformRecipe`，`copyDataComponents=false`：产物只带自己构造的组件，不复制基础物品的组件。
- 只允许 `key`、`type`、`template`、`base`、`addition`、`count` 字段。

## 6. 烹饪站点（熔炉 / 高炉 / 烟熏炉 / 营火）

```yaml
recipe:
  key: craftismine:hasumi_halo_smelt
  type: smelting
  input: craftismine:raw_caramel
  count: 1
  experience: 0.35
  time: 40
```

`type` 与站点对应关系：

| `type` | 站点 | 默认时间 |
|---|---|---|
| `smelting` / `furnace` | 熔炉 | 200 tick |
| `blasting` / `blast_furnace` | 高炉 | 200 tick |
| `smoking` / `smoker` | 烟熏炉 | 200 tick |
| `campfire` | 营火 | 600 tick |

- `input` 是唯一的精确输入材料；`count` 默认 `1`，不超过产物最大堆叠。
- `experience` 可省略，默认 `0.0`，范围 0–1000。
- `time` 可省略，默认值见上表，范围 1–72000 tick。
- 同一站点下相同 `input` 只能有一条烹饪配方；不同炉型之间可以各有一条（例如同一输入分别配置熔炉、高炉、烟熏炉、营火）。
- 只允许 `key`、`type`、`input`、`count`、`experience`、`time` 字段。

## 7. 校验与冲突

`check`、`reload` 在替换运行中快照前统一校验；失败时保留原配置与原配方。

- 配方引用的自定义物品必须存在；启用中的配方要求其自定义原料与产物（产物总是自身）都已启用。禁用物品的配方仍参与语法、引用和冲突检查。
- 禁止自引和重复 `key`。有序配方按实际材料和图案判重，忽略外围空格、符号命名和左右镜像；相同材料摆成不同图案可以注册。无序配方不能和任何使用相同材料及数量的配方同时注册，因为它不限制摆放方式。酿造按 `(input, ingredient)` 判重，锻造按 `(template, base, addition)` 判重，烹饪按 `(站点, input)` 判重。
- 非合成台配方不能带 `pattern`，`shape` 必须为空；配方对象与 YAML 中未列出的多余字段会被拒绝。
- 配方 `key` 不能与 Bukkit 中已有的其他配方（包括数据包/其他插件）冲突。
- 管理员仍需自行检查与其他插件同形但不共享 `key` 的配方、跨插件间接循环及经济平衡。
- 重载失败、原生注册失败时会清掉已加的半成品并尽力恢复旧配方；Bukkit 不提供跨插件事务，异常后请对照服务端日志和配置。

## 8. 为什么原版配方不会“串用”

Paper 26.3 的 `RecipeManager` 会从同类配方桶的末尾向前挑选匹配项。测试服上原版/数据包配方也会报告 `runtimeAddedRecipe=true`，因此不能只依赖注册时的优先顺序。`Recipes.ensurePriority()` 会在每次注册/重载后，以及运行期间每 100 tick，把本插件的配方持有者移动到对应 `RecipeType` 桶的末尾；反射失败时只警告一次并保持原顺序。因此：

- 当合成格同时满足 CraftisMine 配方和某个原版/数据包配方时，CraftisMine 配方胜出。例：用 5 个 `craftismine:custom_leather` 摆出皮革帽图案，得到自定义帽而不是原版皮革帽；同样图案用普通皮革仍然得到原版皮革帽。
- 合成格没有匹配任何 CraftisMine 配方、却匹配了原版配方且含本插件自定义物品时，`PrepareItemCraftEvent` 清空结果，`CraftItemEvent` 再次取消点击作为兜底。

`RecipeIsolation` 还会在以下原版配方入口拦截含有 CraftisMine 物品的输入（清空/取消结果）：

| 入口 | 处理 |
|---|---|
| 工作台、玩家 2×2 合成 | 清空非 CraftisMine 配方的结果，并取消点击兜底 |
| 合成器方块（Crafter） | 非 CraftisMine 配方取消 |
| 铁砧、砂轮、锻造台、切石机、制图台、织布机 | 清空 `PrepareResultEvent` 结果（`PrepareAnvilEvent` 等共用同一事件处理器） |
| 熔炉、高炉、烟熏炉 | `BlockCookEvent` 命中本插件对应站点配方时放行；未命中的受保护输入拦截，受保护的燃料也不会被消耗 |
| 营火 | 受保护物品只有命中本插件营火配方时才允许放上营火；未命中的受保护输入保持原样，不占住格位 |
| 酿造台 | 任意药水槽或原料槽含 CraftisMine 物品时，只有所有非空药水槽都用本插件酿造配方与当前原料精确匹配才放行；否则取消 `BrewEvent`，受保护的酿造燃料也不会被消耗 |
| 锻造台 | 模板/基础/附加槽含受保护物品时，只有 `SmithingInventory.getRecipe()` 指向本插件锻造配方（或测试替身的兜底匹配）才放行；否则 `PrepareResultEvent` 清空结果、`SmithItemEvent` 取消 |

保护范围按 CraftisMine PDC 标记判断：已识别物品、旧版本/已下架物品只要仍带 `craftismine:id` 或 `craftismine:revision` 也会被拦下。**不属于本插件 PDC 体系的第三方物品（例如 CraftEngine 物品）不在保护范围内**；它们也不会满足 CraftisMine 的自定义材料引用。

未接管：堆肥、附魔、村民交易以及物品被当作方块/容器等非配方用途。原版配方书可能仍显示使用基础底材的原版配方；点击后即使把自定义物品放上合成格，结果也会被清空。

## 9. 热重载与排查

- `/craftismine check`：校验候选配置与冲突，不替换运行状态。
- `/craftismine reload`：校验并替换物品与配方，清理旧配方并重新注册。
- `/craftismine recipes`：列出当前已注册配方及其形态与产物。
- `/craftismine list`：列出当前启用物品 ID。
- 全部命令需要 `craftismine.admin`（默认 OP）；`give` 还额外需要显式授予的 `craftismine.demo`。

示例见 `src/main/resources/items/cap.yml`（有序、禁用）以及本文件中的糖/糖果示例。
