# CraftisMine

面向大黑狗服务器的 Paper 自定义物品、配方与生物掉落框架。以原版数据组件描述内容，尽量复用 Minecraft 的物品与制作机制，不要求安装 CraftEngine。

## 功能

- **物品**：YAML 定义底材、名称、模型、装备位置等原版数据组件；按完整物品组件识别，不写入隐藏的插件身份 PDC。
- **制作**：支持有序/无序合成、切石、熔炉/高炉/烟熏炉/营火、锻造和酿造配方；自定义物品与原版配方隔离。
- **掉落**：按生物配置掉落概率、数量、玩家击杀条件和抢夺附魔加成。
- **运行管理**：配置检查、事务式重载、配方和物品查询、命令补全。
- **扩展接口**：提供物品创建、识别及区域策略 API；DogServerCore 正式区域提供者尚需接入。

## 技术架构

| 层 | 职责 |
| --- | --- |
| `api` | 公共接口和区域上下文契约 |
| `rules` | 物品、配方和行为规则 |
| `paper` | 配置、组件解析、事件、配方注册与掉落适配 |

Java 25、Paper 26.3 API、Gradle。Java/基岩资源包独立维护；现有实现已进行双端联调，不代表所有内容无需资源包即可显示。当前版本 **0.5.1**；尚未部署正式服。

## 安装与配置

使用 JDK 25 构建：`./gradlew build`（Windows：`gradlew.bat build`），产物 `build/libs/CraftisMine.jar` 放入 Paper 的 `plugins/`。启动后按需在 `plugins/CraftisMine/` 配置：

- `items/`：物品 YAML
- `recipes/`：制作站点配方 JSON
- `drops/`：生物掉落 YAML

管理员命令：`/craftismine check`、`reload`、`list`、`recipes`、`inspect`、`why`（权限 `craftismine.admin`）。

## 文档

[物品与配方](docs/Recipes.md) · [生物掉落](docs/Drops.md) · [双端资源](docs/Assets.md) · [扩展 API](docs/Integration.md) · [验证记录](docs/Verification.md) · [贡献指南](CONTRIBUTING.md)
