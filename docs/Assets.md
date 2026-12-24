# 双端素材说明（0.4）

0.4 的物品定义通过原版 `components` 携带显示相关组件。插件只负责用物品栈 codec 把这些组件写到 Player 的 ItemStack 上；客户端外观取决于资源包，而基岩版还需要额外的物品映射与基岩资源包。

## Java 端

- `minecraft:item_model` 填已有的 item model 定义 ID，例如 `archive_halo_re:alice`。对应文件通常在物品定义所在资源包的 `assets/<namespace>/items/<path>.json`，模型与纹理由它引用。
- 名称通过 `minecraft:custom_name`（或 `minecraft:item_name`）组件设置；旧的 `display` 字段不再存在。
- 物品栏与穿戴外观可能使用同一个 item model definition 的不同 `display_context`（如 `head` 与 fallback）。资源包需要为对应上下文提供模型。
- 不需要在物品配置里写任何 Java 模型“登记 ID”；`identify` 只看完整 `material + components`。

## 基岩端

- 基岩端的自定义物品标识与资源包不由 CraftisMine 自动生成；可通过 CraftEngine 的 Geyser 扩展或独立的 Geyser custom mappings 完成。
- 0.3 测试中验证过的做法是：在 CraftEngine 资源包中放 `item_model` 所需资源，定义与 CraftisMine 物品同 `material`、同 `item_model` 的 CE 代理物品；CE 生成 Bedrock 物品定义、`client.mcpack` 与 `cedata`，Geyser 扩展再按 item_model 映射带相同 `item_model` 的 Java 物品。代理物品需要 `equippable` 的 `slot: head` 且**不带 `asset_id`**，CE 才会生成自定义头部的 `_view_head` attachable。
- 这不是 CraftisMine 的必需依赖；若未安装 CE/Geyser，本插件仍只在 Java 端工作，`components` 中的 `item_model` 也只由 Java 资源包解析。
- CE 修改后：启动时 CE 一般晚于 Geyser 加载，通常需要先重启一次让 CE 生成 `cedata`，再重启一次让 Geyser 读到新的 `cedata`（或用 CE 重载流程触发扩展重载）。

## 示例：3D 头部护甲（Java）

```yaml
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

- `equippable` 没有 `asset_id`，因此 Java 不会用原版盔甲层覆盖该 item model；穿戴时使用 item model definition 的 `head` 上下文。
- `slot` 顶层字段只影响 CraftisMine 的效果判定，和 `minecraft:equippable` 的可佩戴槽位不是同一件事；此物品不需要写顶层 `slot`（可由底材推断为 HEAD）。

## 验收点

- Java：物品栏/手持显示 fallback 图标，穿戴显示对应上下文模型；`identify` 对定义物品成功。
- 基岩：与 Java 同一 `item_model` 映射的 Bedrock 物品显示对应图标与穿戴模型；Geyser 启动日志无该物品的注册冲突。
- 资源包未安装时只影响客户端显示，不应改变 item 身份、配方匹配或隔离行为。
