# CraftisMine

大黑狗服务器的 Paper 自定义物品、配方与生物掉落框架，复用 Minecraft 原版数据组件。

**当前版本：0.5.1-Java25-Paper26.3-build277-Gradle**

## 主要功能

| 分类 | 功能 |
| --- | --- |
| 物品 | 原版数据组件、名称、模型、装备、自定义物品识别 |
| 配方 | 有序/无序合成、切石、烧炼、锻造、酿造与配方隔离 |
| 掉落 | 生物掉落概率、数量、玩家击杀条件、抢夺加成 |
| 管理 | 配置检查、重载、配方和物品查询、命令补全 |

## 技术架构

- **API**：物品创建、识别、区域策略契约。
- **规则**：物品、配方与行为规则。
- **Paper 适配**：组件解析、事件、配方注册与掉落；不依赖 CraftEngine。

## 使用

配置目录：`plugins/CraftisMine/items/`、`recipes/`、`drops/`。管理员入口 `/craftismine check`、`reload`、`list`、`recipes`、`inspect`、`why`。

Java 与基岩资源包单独维护，已进行双端联调，尚未部署正式服，DogCore 区域提供者尚需接入。

## 开发与构建

```powershell
.\gradlew.bat build
```

产物：`build/libs/CraftisMine.jar`。

| 文档 | 内容 |
| --- | --- |
| [Recipes](docs/Recipes.md) | 物品与配方 |
| [Drops](docs/Drops.md) | 生物掉落 |
| [Assets](docs/Assets.md) | 双端资源 |
| [Integration](docs/Integration.md) | 扩展 API |
| [Verification](docs/Verification.md) | 验证记录 |

## 开源协议

开发者：enderLuoxh。自有原创代码使用 [MIT](LICENSE)，第三方依赖与资源保留各自授权。
