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
    chance: 0.5
    count: 1
    only_player_kill: true
  - id: craftismine:arcane_sugar
    chance: 0.25
    count: 2
```

## 字段

| 字段 | 必填 | 说明 |
|---|---|---|
| `entity` | 是 | 生物实体 ID，例如 `minecraft:zombie`、`minecraft:husk` |
| `drops` | 是 | 非空掉落条目列表；同一文件内逐条独立掷概率 |
| `drops[].id` | 是 | 已启用的 CraftisMine 物品定义 ID |
| `drops[].chance` | 否 | 0–1 的概率，默认 `1.0`；`0` 不掉，`1` 必掉 |
| `drops[].count` | 否 | 1–64，默认 `1`；超过该物品最大堆叠时拆成多组掉落 |
| `drops[].only_player_kill` | 否 | 布尔，默认 `false`；为 `true` 时只有玩家击杀才会掉落 |

- 同一生物可以出现在多个文件里；它们的掉落会全部叠加。
- `chance` 为每次死亡、每条掉落独立投掷，不是保底。
- 掉落会追加到原版/其他插件已有的 `EntityDeathEvent` 掉落列表中，不替换原版掉落。
- 普通死亡事件在 `MONITOR` 优先级处理；当前不额外计算抢夺附魔加成。
- 若 `entity` 写成不存在的实体 ID，配置仍会加载但不会命中；请以当前版本实体 ID 为准。
- `drops.id` 指向的物品必须存在且已启用；不存在/禁用时 `check`、`reload` 会报错并保留旧表。
- `drops.yaml` 的解析同样会忽略 `_` 开头的注释字段，并拒绝未知字段。

## 概率与重载

- `/craftismine check`、`/craftismine reload` 会一起重新读取并校验 `items/`、`recipes/`、`drops/`。
- 修改 `drops/` 后不需要重启：`/craftismine reload` 即可切换规则。
- 旧物品不会因为重新定义而自动变化；掉落的物品始终按当前定义生成。

## 测试服示例

测试服的 `drops/zombie.yml`：

- 僵尸被玩家击杀时 50% 掉落 `craftismine:alice_halo` ×1；
- 任意来源击杀时 25% 掉落 `craftismine:arcane_sugar` ×2；
- 其他僵尸原有掉落不受影响。

可用 `/summon minecraft:zombie` 生成僵尸，再用玩家近战击杀测试；`/craftismine reload` 会应用改动。
