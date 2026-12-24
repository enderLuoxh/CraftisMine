# 双端素材对照

三个独立交付物分别为插件配置、Java 包、基岩包及其 Geyser 映射。插件只在生成物品时应用 java_model。bedrock_id 供对照和重复检查，填写它不会创建基岩注册项。服务器逻辑始终读取 PDC。

1. 分配稳定 ID，例如 craftismine:sample_cap。在表格或 PR 中记录 ID、底材、Java 模型、Bedrock ID、两端素材版本和负责人。check 检查格式、重复底材与模型组合、重复 Bedrock ID 和引用，无法检查实际客户端文件。
2. Java 维护者先在独立包中确认模型定义、纹理和佩戴外观。java_model 填已有的命名空间引用，常见位置为 assets/<namespace>/items/<path>.json。物品栏模型与穿戴模型需分别验收。示例引用原版模型用于无包测试。头胸腿脚物品的 java_model 若使用非 `minecraft:` 命名空间，插件会重建不带 asset_id 的 equippable 组件，使该模型的对应 display_context（如 `head`）参与穿戴渲染；使用 `minecraft:` 模型时保留原版装备层渲染。
3. 基岩维护者根据目标 Geyser 版本支持的原生 JSON 格式，在独立维护的 custom_mappings 中按底材及可区分的 item_model 条件配对，将标识对齐 bedrock_id，另由 packs 中的包提供图标、纹理与穿戴表现。本机配置 enable-custom-content 和 force-resource-packs 已开启，未修改。示例的原版模型无法与普通底材可靠区分，禁止直接对所有同底材物品套映射，正式配对先换成专属模型。如果目标版本不能区分，保持原版回退，记录为未支持。
4. 用两个客户端分别比对普通底材和自定义物品的背包、手持、穿戴、跨世界、重连与无包表现。素材失败不能改变身份和区域策略。没有生成包、转换工具或扩展。

未来方块可共享命名空间与资源引用约定。独立设计 BlockDefinition、注册表和运行时适配，按具体方块核验 Geyser 原生能力。当前物品定义不承载方块状态，未接管放置、掉落、持久化或方块映射。
