# CraftisMine 0.5

大黑狗 Paper 26.3 自定义物品与配方框架。插件名 CraftisMine，Gradle 的 jar 任务固定输出 `build/libs/CraftisMine.jar`。

0.4 把物品定义和配方拆开：`items/` 用 `material` + `components` 描述物品，`recipes/` 用原版风格的 JSON 描述合成、切石、烧炼、锻造和酿造配方。此版本已在 Paper 26.3 测试服与 Geyser 基岩端联调，尚未在正式服部署。
0.5 新增 `drops/` 怪物掉落配置：可按生物、概率、数量与是否仅玩家击杀配置掉落，掉落物直接按物品定义生成；抢夺加成套用原版 `random_chance_with_enchanted_bonus` 的 `enchanted_chance` LevelBasedValue 写法。

## 配置目录

```text
plugins/CraftisMine/
├─ items/
│  └─ <物品>.yml
├─ recipes/
│  ├─ crafting/       # minecraft:crafting_shaped / crafting_shapeless
│  ├─ stonecutting/   # minecraft:stonecutting
│  ├─ furnace/        # minecraft:smelting / blasting / smoking / campfire_cooking
│  ├─ smithing/       # minecraft:smithing_transform
│  └─ brewing/        # minecraft:brewing
└─ drops/
   └─ <生物>.yml      # entity + drops（概率/数量/仅玩家击杀）
```

- 物品 ID 由 `items/` 下的相对路径生成：`items/alice_halo.yml` → `craftismine:alice_halo`。
- 配方 ID 由相对 `recipes/` 的路径生成：`recipes/crafting/alice_halo.json` → `craftismine:crafting/alice_halo`。
- 旧版“物品 YAML 内嵌 recipe”的写法不迁移，也不再接受。
- 一个产物可以有多条配方；配方位于哪个目录，其 `type` 必须属于该目录允许的类型。
- 加载/重载前会完整校验；失败时保留旧配置和旧配方。
- 怪物掉落见 [怪物掉落](docs/Drops.md)：

```yaml
# drops/zombie.yml
entity: minecraft:zombie
drops:
  - id: craftismine:alice_halo
    unenchanted_chance: 0.5
    enchanted_chance:
      type: minecraft:linear
      base: 1.0
      per_level_above_first: 0.0
    count: 1
    only_player_kill: true
```

## 物品定义

```yaml
# items/alice_halo.yml -> craftismine:alice_halo
material: minecraft:netherite_helmet
components:
  minecraft:custom_name: "alice 的光环"
  minecraft:item_model: archive_halo_re:alice
  minecraft:equippable:
    slot: head
    equip_sound: minecraft:item.armor.equip_netherite
    allowed_entities: minecraft:player
    equip_on_interact: true
```

- `material`：必填，`minecraft:` 物品 ID。
- `components`：可选，原版数据组件映射；直接按对应版本的物品组件语法写。示例见 [0.4 素材说明](docs/Assets.md)。
- `enabled`：可选，默认 `true`。
- `slot`：可选；省略时只根据底材推断护甲槽（`_HELMET`→`HEAD` 等），其它为 `NONE`。`slot` 只是 CraftisMine 效果判定用，不是原版 `equippable` 组件。
- `effects`：可选，默认 `[]`；支持 `wear_cue`（最低饥饿值 0–20，需护甲/非手槽）与 `hit_cue`（最低伤害 1–100，需 `slot: HAND`）。每件最多一个。
- 0.3 的 `display`、`java_model`、`bedrock_id`、`revision`、`schema` 和 `id` 字段不再使用：名称、模型、装备等由 `components` 表达，身份由完整 `material + components` 决定。
- 物品制作时不再写入隐藏的 CraftisMine PDC；`identify` 通过比较 `material + components` 找出对应定义。两个启用的定义不能有相同的 `material + components`。

## 配方结构

配方是 JSON（也接受 YAML 的 JSON 子集）。顶层 `type` 使用原版命名空间 ID。公共可选字段 `group`、`category`、`show_notification` 会被接受并忽略；`_` 开头的顶层字段/注释字段会被忽略。

每个原料先写在 `raw` 里，之后用 `key` 引用：

```json
{
  "type": "minecraft:crafting_shaped",
  "raw": [
    { "key": "S", "id": "craftismine:arcane_sugar", "components": {} },
    { "key": "R", "id": "minecraft:redstone" }
  ],
  "pattern": [" S ", "SRS", " S "],
  "result": {
    "id": "craftismine:alice_halo",
    "count": 1,
    "components": { "minecraft:enchantment_glint_override": true }
  }
}
```

- `raw[].key`：单字符、配方内唯一，并且必须被该配方的 pattern/ingredients/ingredient/template/base/addition/input/reagent 使用。
- `raw[].id`：`minecraft:<物品>` 或 `craftismine:<物品定义 ID>`。
- `raw[].components`：可选的**组件匹配谓词**。它是原版 `DataComponentPredicate` 的 JSON 语法，例如 `potion_contents.effects.contains`，不是产物组件补丁。未写/`{}` 表示只按 id 匹配：
  - `minecraft:<id>` 不写 components → 只匹配**没有任何额外组件的纯原版物品**（例如 `minecraft:glowstone_dust` 不会匹配带 `custom_name` 的自定义星尘）。
  - `minecraft:<id>` 写 components → 底材 + 给定组件谓词（允许额外组件）。
  - `craftismine:<id>` → 先要求实际物品与物品定义的完整 `material + components` 相等；若还写了 components，再额外满足该谓词。
- `result`（酿造用 `output`）是原版 `ItemStackTemplate` 结构：`id`、可选的 `count`（默认 1，1–64）、可选的 `components`（产物组件补丁）。
  - `id` 为 `craftismine:<id>`：以该物品定义的 `components` 为底，再应用 `result.components`。
  - `id` 为 `minecraft:<id>`：以原版物品为底，应用 `result.components`。
  - `count` 不能超过最终物品的最大堆叠数。
- 旧版 `key` 配方字段、`ingredients` 内联物品 ID、标签、多选一数组和 `type: shaped` 等插件自定义类型名都不再使用；一律通过 `raw` 引用原料。

### 配方类型

| 目录 | 允许的 `type` | 关键字段 |
|---|---|---|
| `crafting/` | `minecraft:crafting_shaped` | `raw`、`pattern`、`result` |
| `crafting/` | `minecraft:crafting_shapeless` | `raw`、`ingredients`（key 列表）、`result` |
| `stonecutting/` | `minecraft:stonecutting` | `raw`、`ingredient`（key）、`result` |
| `furnace/` | `minecraft:smelting`、`blasting`、`smoking`、`campfire_cooking` | `raw`、`ingredient`、`result`、可选 `experience`（0–1000，默认 0）、`cookingtime`（1–72000；默认 200，营火 600） |
| `smithing/` | `minecraft:smithing_transform` | `raw`、`template`、`base`、`addition`、`result` |
| `brewing/` | `minecraft:brewing` | `raw`、`input`、`reagent`、`output` |

- `crafting_shaped`：`pattern` 为 1–3 行、每行 1–3 字符的矩形；空格是空位。
- `crafting_shapeless`：`ingredients` 为 1–9 个 raw key；重复 key 表示数量。
- `smithing_transform` 使用 `copyDataComponents=true`：**先复制 base 的原组件，再应用 result.components**。`result.id` 指向物品定义时，该定义的组件也作为 result 补丁的一部分生效。
- `brewing` 的 `output.components` **直接定义产物组件**，不会从 input/reagent 复制组件。
- 不支持的 `type`（如 `crafting_transmute`、`crafting_dye`、`crafting_imbue`、`crafting_decorated_pot`、`crafting_special_*`、`smithing_trim`、`stonecutting` 以外的特殊类型）会直接报错。

完整字段、匹配语义和示例见 [配方表与组件隔离](docs/Recipes.md)。构建该版本所需的组件与物品栈解析逻辑位于 `paper/Components.java`。

## 隔离

- 物品是否属于 CraftisMine 由“完整 `material + components` 是否等于某个已启用定义”判断；没有隐藏 PDC。
- 本插件配方命中时放行：合成台/2×2、酿造台、锻造台、切石机、熔炉/高炉/烟熏炉/营火。
- 其它含 CraftisMine 物品的原版配方入口仍由 `RecipeIsolation` 清空或取消：合成台、合成器、铁砧、砂轮、切石机、制图台、织布机、酿造台、烹饪站点等。
- 详情：见 [docs/Recipes.md](docs/Recipes.md)。

## 运维命令

全部要求 `craftismine.admin`（默认 op）；`/craftismine give` 还要求显式授予 `craftismine.demo`。
支持 Tab 补全：动作、`give` 的已启用物品 ID、`why` 的 trigger 名称。

- `/craftismine check`：解析 items + recipes 并检查冲突，不替换运行状态。
- `/craftismine reload`：重新读取并注册；失败保留旧表。
- `/craftismine list`：列出已启用物品 ID。
- `/craftismine recipes`：列出已注册配方、站点与产物数量。
- `/craftismine inspect`：查看主手身份。
- `/craftismine why [trigger]`：查看当前区域/触发器策略。

## 开发与验证

- 源码分层：`api` 公共契约，`rules` 定义校验与纯规则（含 `RecipeSpec`），`paper` 负责 Paper 适配、配置解析、组件 codec、配方注册与隔离。
- `./gradlew build`（Windows：`gradlew.bat build`）会运行 `regression` 并产出 `build/libs/CraftisMine.jar`。
- `./verify.ps1 -Jdk <JDK25> -PaperHome <Paper 26.3 目录>` 使用 Paper 依赖在内存编译并运行回归；需要目录内名为 `paper.jar` 的 Paper 26.3 服务端。
- 测试服（位于仓库外）包含 17 个物品、11 条配方（覆盖全部五类目录），以及用于验证组件谓词、结果组件、base 组件复制和酿造 output 组件的测试配置；这些不属于仓库。
- 0.4 的验证记录见 [docs/Verification.md](docs/Verification.md)。0.2/0.3 历史记录保留在文件后半部分。
