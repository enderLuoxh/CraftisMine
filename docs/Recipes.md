# 配方表与组件匹配（0.4）

0.4 起，物品定义与配方分开存放：

```text
plugins/CraftisMine/
├─ items/<相对路径>.yml
└─ recipes/
   ├─ crafting/
   ├─ stonecutting/
   ├─ furnace/
   ├─ smithing/
   └─ brewing/
```

- 物品 ID 为 `craftismine:<items 相对路径去掉扩展名>`。
- 配方 ID 为 `craftismine:<recipes 相对路径去掉 .json>`，例如 `recipes/crafting/alice_halo.json` → `craftismine:crafting/alice_halo`。
- 一个物品可以有多条配方。配方文件与物品文件除 ID 引用外没有归属关系。
- 配方 JSON 采用原版字段结构，原料通过 `raw` 表统一声明后再用 `key` 引用。
- 旧的 `items/*.yml` 内嵌 `recipe` 语法已移除，不迁移。

## 1. 物品定义

```yaml
# items/arcane_sugar.yml
material: minecraft:sugar
components:
  minecraft:custom_name: "魔糖"
```

可行字段：

| 字段 | 必填 | 说明 |
|---|---|---|
| `material` | 是 | `minecraft:` 物品 ID；组件码解码器解析为 ItemStack 的底材 |
| `components` | 否 | 原版数据组件映射；支持所有组件，包含 `item_model`、`custom_name`、`custom_data`、`equippable`、`attribute_modifiers` 等；默认空 |
| `enabled` | 否 | 默认 `true`；禁用定义保留语法检查，但不在活动快照中 |
| `slot` | 否 | CraftisMine 效果槽位 `HEAD/CHEST/LEGS/FEET/HAND/OFF_HAND/NONE`；省略时按底材名推断护甲槽（`_HELMET`→`HEAD`、`_CHESTPLATE`→`CHEST`、`_LEGGINGS`→`LEGS`、`_BOOTS`→`FEET`），其它为 `NONE` |
| `effects` | 否 | 默认 `[]`；最多一项：`wear_cue`（`threshold` 0–20，需护甲/非手槽）或 `hit_cue`（`threshold` 1–100，需 `slot: HAND`） |

- `slot` 只用于 CraftisMine 的效果触发器；是否可佩戴、戴在哪个槽由 `minecraft:equippable` 组件决定。
- 物品身份完全由 `material + components` 决定。启用定义中不允许两个定义拥有相同的 `material + components`。
- 不再有 `revision`、`display`、`java_model`、`bedrock_id`、`schema`、`id` 字段，也不会自动向 `minecraft:custom_data` 注入隐藏 PDC。
- `components` 使用服务端原版物品栈编解码器解析；非法组件会令 `check` / `reload` 失败。

## 2. `raw` 原料表

每个配方顶层都有 `raw` 数组（至少有 1 项）：

```json
"raw": [
  { "key": "S", "id": "craftismine:arcane_sugar", "components": {} },
  { "key": "R", "id": "minecraft:redstone" }
]
```

| 字段 | 说明 |
|---|---|
| `key` | 单字符（非空白），配方内唯一；必须被后续字段实际引用 |
| `id` | `minecraft:<物品 ID>` 或 `craftismine:<物品定义 ID>` |
| `components` | 可选；组件匹配谓词（原版 `DataComponentPredicate` 的 JSON 写法），默认空 |

匹配规则：

- `minecraft:<id>` 不写 `components`：只匹配**没有任何额外组件的纯原版物品**（例如 `minecraft:glowstone_dust` 不会匹配带 `custom_name` 的自定义星尘）。
- `minecraft:<id>` 写 `components`：底材匹配，且组件谓词匹配（允许额外组件）。谓词使用原版数据组件谓词格式，例如：
  ```json
  "components": {
    "minecraft:potion_contents": {
      "effects": { "contains": [
        { "minecraft:regeneration": {
            "amplifier": { "min": 1, "max": 1 },
            "duration": { "min": 200, "max": 200 } } }
      ] }
    }
  }
  ```
- `craftismine:<id>`：先要求实际物品与物品定义的完整 `material + components` 相等（按原版 ItemStack 等值比较）；如果还写了 `components`，则再要求它匹配该组件谓词。
- 谓词中写的组件必须存在并满足原版谓词语义；`custom_data` 使用原版 `CustomDataPredicate` 的匹配语义，不是手工比较几个键。
- `raw` 的 `key` 在后面的引用中必须覆盖全部 raw 项；多一个未使用项或引用不存在的 key 都会报错。

## 3. 五种配方目录

所有配方顶层有 `type`。允许的可选原版字段 `group`、`category`、`show_notification` 会被接受并忽略；`_` 开头的字段（如 `_comment`、`_coupling_warning`）会被忽略。

### 3.1 `crafting/`

#### 有序：`minecraft:crafting_shaped`

```json
{
  "type": "minecraft:crafting_shaped",
  "raw": [
    { "key": "S", "id": "craftismine:arcane_sugar" },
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

- `pattern`：1–3 行、每行 1–3 个字符，所有行等宽；空格是空位。
- 非空格字符必须是 `raw` 的 key；所有 raw key 必须出现。
- `result` 为原版结果模板，见 §4。

#### 无序：`minecraft:crafting_shapeless`

```json
{
  "type": "minecraft:crafting_shapeless",
  "raw": [
    { "key": "S", "id": "craftismine:arcane_sugar" },
    { "key": "P", "id": "minecraft:paper" }
  ],
  "ingredients": ["S", "P"],
  "result": { "id": "craftismine:shiroko_halo" }
}
```

- `ingredients` 为 1–9 个 raw key；重复 key 表示多个同类原料。
- 不写 `count` 时结果为 1。

### 3.2 `stonecutting/`

`type` 只能是 `minecraft:stonecutting`。字段：`raw`、`ingredient`（单个 raw key）、`result`。示例：

```json
{
  "type": "minecraft:stonecutting",
  "raw": [ { "key": "I", "id": "craftismine:star_core" } ],
  "ingredient": "I",
  "result": { "id": "craftismine:hasumi_halo", "count": 1 }
}
```

该目录对应的原版类型是 `minecraft:stonecutting`，不是 `shapeless`；不要把它放进 `crafting/`。

### 3.3 `furnace/`

支持四种原版烹饪 type：

| `type` | 站点 | 默认 `cookingtime` |
|---|---|---|
| `minecraft:smelting` | 熔炉 | 200 |
| `minecraft:blasting` | 高炉 | 200 |
| `minecraft:smoking` | 烟熏炉 | 200 |
| `minecraft:campfire_cooking` | 营火 | 600 |

字段：`raw`、`ingredient`（单个 key）、`result`、可选 `experience`（0–1000，默认 0）、可选 `cookingtime`（整数，1–72000；默认见上表）。

```json
{
  "type": "minecraft:smelting",
  "raw": [ { "key": "I", "id": "craftismine:raw_caramel" } ],
  "ingredient": "I",
  "cookingtime": 40,
  "experience": 0.35,
  "result": { "id": "craftismine:hasumi_halo" }
}
```

同一个输入可以分别有熔炉、高炉、烟熏炉、营火配方，也可以因为新增多配方而拥有多条同站点配方（按注册顺序后加入者优先）。

### 3.4 `smithing/`

`type` 只能是 `minecraft:smithing_transform`。字段：`raw`、`template`、`base`、`addition`（三个不同的 raw key）、`result`。

```json
{
  "type": "minecraft:smithing_transform",
  "raw": [
    { "key": "T", "id": "craftismine:star_template" },
    { "key": "B", "id": "craftismine:starlight_blade_base" },
    { "key": "A", "id": "craftismine:star_core" }
  ],
  "template": "T",
  "base": "B",
  "addition": "A",
  "result": {
    "id": "craftismine:mika_halo",
    "components": { "minecraft:unbreakable": {} }
  }
}
```

原版行为：`copyDataComponents=true` —— 先复制 `base` 的组件，再应用 `result` 的组件补丁。示例中 base 的 `enchantment_glint_override` 会被复制，若 base 的名称等未在 result 的组件模板中覆盖则也会保留。

### 3.5 `brewing/`

`type` 只能是 `minecraft:brewing`。字段：`raw`、`input`、`reagent`（两个不同的 raw key）、`output`（不是 `result`）。

```json
{
  "type": "minecraft:brewing",
  "raw": [
    { "key": "I", "id": "minecraft:potion", "components": {
      "minecraft:potion_contents": {
        "effects": { "contains": [
          { "minecraft:regeneration": {
              "amplifier": { "min": 1, "max": 1 },
              "duration": { "min": 200, "max": 200 } } }
        ] }
      }
    } },
    { "key": "R", "id": "minecraft:nether_star" }
  ],
  "input": "I",
  "reagent": "R",
  "output": {
    "id": "minecraft:potion",
    "components": {
      "minecraft:potion_contents": { "custom_effects": [
        { "id": "minecraft:regeneration", "amplifier": 2, "duration": 400 }
      ] },
      "minecraft:custom_name": "附魔金苹果药水"
    }
  }
}
```

- `input` 在 26.3 对应原版 `PotionIngredient`，组件谓词（如 `potion_contents.effects.contains`）通过 `raw[].components` 表达。
- `output.components` **直接定义产物的最终组件**；不会从 input 或 reagent 复制组件。`output.id` 为 `craftismine:<id>` 时先以该定义的组件为底再叠加 output 补丁。
- `count` 可写在 `output` 中（默认 1），不可超过产物最大堆叠。

## 4. `result` / `output` 结构

`crafting`、`stonecutting`、`furnace`、`smithing` 使用 `result`；`brewing` 使用 `output`。二者结构相同：

```json
{
  "id": "craftismine:alice_halo",
  "count": 1,
  "components": { "minecraft:enchantment_glint_override": true }
}
```

- `id` 必填；`count` 默认 1、范围 1–64 且不能超过产物最大堆叠；`components` 默认空。
- `id` 为 `minecraft:<物品>`：原版物品为底材，`components` 作为组件补丁。
- `id` 为 `craftismine:<物品定义>`：先取该物品定义的完整组件作为底，再应用这里写的 `components`（同名组件覆盖）。
- 结果用服务端原版物品栈 codec 解析，因此允许任意原版数据组件，包括 `item_model`、`custom_name`、`custom_data`、`equippable`、`unbreakable`、`potion_contents`、`attribute_modifiers` 等。
- 物品栈的结果组件是**补丁**；不要把它和 `raw[].components` 的匹配谓词混淆。

## 5. 不支持的配方类型

以下原版类型不在支持范围内，遇到会报 `unsupported recipe type`，也不做近似回退：

- `minecraft:crafting_transmute`
- `minecraft:crafting_dye`
- `minecraft:crafting_imbue`
- `minecraft:crafting_decorated_pot`
- `minecraft:crafting_special_*`
- `minecraft:smithing_trim`
- 其他未列出的特殊类型。

## 6. 校验与错误

- `items/` 文件扩展名 `.yml`/`.yaml`，`recipes/` 文件扩展名 `.json`。
- 配方必须在 `crafting/`、`stonecutting/`、`furnace/`、`smithing/`、`brewing/` 五个目录之一；`type` 必须与该目录匹配。
- 每个 `raw.key` 恰好使用一次（按声明数量），缺少 raw、多余 raw、重复 key 都会报错。
- 出现的 JSON/YAML 未知字段（除 `_` 注释和允许的原版 `group`/`category`/`show_notification`）会被拒绝。
- 启动/`reload` 时先完整解析并校验物品、配方、组件 codec 与引用，再替换运行中快照；失败保留旧表。
- 不再做 0.3 的旧配方冲突（同材料/图案、酿造对、烹饪输入等）检查；多个配方可以共享相同原料或输入，按注册顺序决定匹配优先级。配方 key 仍需唯一（由文件路径保证）。
- 配方注册时仍会检查是否与其他插件/数据包已有的 recipe key 冲突。

## 7. 运行时优先级与隔离

- `Recipes.ensurePriority()` 在注册/重载后及每 100 tick 将本插件配方持有者移到各 `RecipeType` 桶末尾（`CRAFTING`、`SMELTING`、`BLASTING`、`SMOKING`、`CAMPFIRE_COOKING`、`SMITHING`、`BREWING`、`STONECUTTING`）。
- 原料使用 `exactChoice`（不写 `components` 的 `minecraft:` 纯原版物品、无额外谓词的 `craftismine:` 定义）或 `predicateChoice`（有组件谓词时）；谓词由原版 Ingredient stack predicate 调用。
- `RecipeIsolation` 以“完整 `material + components` 等于某个启用定义”判断受保护物品：
  - 本插件配方命中时放行：合成台/2×2、合成器、酿造台、锻造台、切石机、熔炉/高炉/烟熏炉/营火。
  - 非本插件配方且含受保护物品时：清空/取消工作台与 2×2、合成器、铁砧、砂轮、切石机、制图台、织布机、酿造台和烹饪站点的结果；受保护的燃料不会被消耗；营火完成时会原样退回受保护输入。
- 因为不再有隐藏 PDC，一个自制物品如果被配方加上额外组件后不再与任何物品定义完全相等，它就不会被 `identify` 识别为受保护物品；请为它定义明确的完整组件集合。
