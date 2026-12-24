# 怪物掉落（0.5）

`plugins/CraftisMine/drops/` 下每个 `.yml` / `.yaml` 文件声明一种生物的掉落规则。掉落时插件用 `api.create(<id>)` 生成物品，因此掉落物与物品定义（material + components）完全一致，不会出现战利品表复制组件导致的版本不一致。

```text
plugins/CraftisMine/
└─ drops/
   └─ zombie.yml
```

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
  - id: craftismine:arcane_sugar
    unenchanted_chance: 0.25
    enchanted_chance:
      type: minecraft:linear
      base: 0.5
      per_level_above_first: 0.25
    count: 2
```

## 字段

| 字段 | 必填 | 说明 |
|---|---|---|
| `entity` | 是 | 生物实体 ID，例如 `minecraft:zombie`、`minecraft:husk` |
| `drops` | 是 | 非空掉落条目列表；同一文件内逐条独立掷概率 |
| `drops[].id` | 是 | 已启用的 CraftisMine 物品定义 ID |
| `drops[].unenchanted_chance` | 否 | 0–1，默认 `1.0`；无抢夺等级（或非玩家击杀）时使用 |
| `drops[].chance` | 否 | `unenchanted_chance` 的简写，不能与它同时写 |
| `drops[].enchanted_chance` | 否 | 原版 LevelBasedValue：有抢夺等级时使用的概率；不写则所有等级都使用基础概率 |
| `drops[].enchantment` | 否 | 提供概率加成的魔咒，仅支持且默认 `minecraft:looting` |
| `drops[].count` | 否 | 1–64，默认 `1`；超过该物品最大堆叠时拆成多组掉落 |
| `drops[].only_player_kill` | 否 | 布尔，默认 `false`；为 `true` 时只有玩家击杀才会掉落 |

- 同一生物可以出现在多个文件里；它们的掉落会全部叠加。
- 每次死亡、每条掉落独立投掷概率，不是保底。
- 掉落会追加到原版/其他插件已有的 `EntityDeathEvent` 掉落列表中，不替换原版掉落。
- 普通死亡事件在 `MONITOR` 优先级处理。
- 若 `entity` 写成不存在的实体 ID，配置仍会加载但不会命中；请以当前版本实体 ID 为准。
- `drops.id` 指向的物品必须存在且已启用；不存在/禁用时 `check`、`reload` 会报错并保留旧表。
- `drops.yaml` 的解析同样会忽略 `_` 开头的注释字段，并拒绝未知字段。

## 抢夺（Looting）

`enchanted_chance` 与 `unenchanted_chance` 套用原版数据包战利品表条件 `minecraft:random_chance_with_enchanted_bonus` 的语义：

- 没有抢夺等级（包括没有玩家击杀、或击杀者主手没有抢夺）→ 使用 `unenchanted_chance`；
- 有抢夺等级（击杀者主手武器的 `minecraft:looting` 等级 ≥ 1）→ 使用 `enchanted_chance`，按抢夺等级求值；
- 与 `only_player_kill` 独立：`only_player_kill: true` 时非玩家击杀连基础掉落也不会发生；抢夺等级只从玩家击杀者的主手武器读取。

`enchanted_chance` 可以是原版 LevelBasedValue 支持的值：

| 写法 | 含义 |
|---|---|
| 数字，如 `0.35` | 常数：所有抢夺等级都使用该概率 |
| `type: minecraft:constant` + `value` | 常数对象写法（等价于直接写数字） |
| `type: minecraft:linear` + `base`、`per_level_above_first` | `base + per_level_above_first × (等级 - 1)` |
| `type: minecraft:lookup` + `values`、`fallback` | `values` 按等级 1..n 取值，超过列表用 `fallback`（也是 LevelBasedValue） |
| `type: minecraft:clamped` + `value`、`min`、`max` | 把内部 LevelBasedValue 的结果夹在 `min..max` |
| `type: minecraft:exponent` + `base`、`power` | 两个 LevelBasedValue 的幂运算 |
| `type: minecraft:levels_squared` + `added` | `等级² + added` |
| `type: minecraft:fraction` + `numerator`、`denominator` | 两个 LevelBasedValue 相除 |

`type` 使用原版命名空间（`minecraft:linear` 等，也可以省略 `minecraft:` 前缀）。`enchanted_chance` 在抢夺 1–3 级时的结果必须是 0–1 的有限数；`unenchanted_chance`/`chance` 也必须在 0–1。实际投掷概率最终限制在 0–1。

示例中：

- `alice_halo`：无抢夺 50%；抢夺 I/II/III 都是 100%（`base: 1.0`）。
- `arcane_sugar`：无抢夺 25%；抢夺 I 50%、II 75%、III 100%。

原版参考：[战利品表谓词](https://zh.minecraft.wiki/w/%E8%B0%93%E8%AF%8D)；[LevelBasedValue](https://minecraft.wiki/w/Enchantment_definition#Level-based_value)。

## 概率与重载

- `/craftismine check`、`/craftismine reload` 会一起重新读取并校验 `items/`、`recipes/`、`drops/`。
- 修改 `drops/` 后不需要重启：`/craftismine reload` 即可切换规则。
- 旧物品不会因为重新定义而自动变化；掉落的物品始终按当前定义生成。

## 测试服示例

测试服的 `drops/zombie.yml` 使用上面的 Looting 配置。可用 `/summon minecraft:zombie` 生成僵尸，再用玩家近战击杀测试：

- 空手/无抢夺武器：`alice_halo` 50%，`arcane_sugar` 25% ×2；
- 抢夺 I：`alice_halo` 100%，`arcane_sugar` 50% ×2；
- 抢夺 II：`alice_halo` 100%，`arcane_sugar` 75% ×2；
- 抢夺 III：两者都 100%。

`/craftismine reload` 会应用改动。
