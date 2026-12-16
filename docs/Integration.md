# API 1 与 DogServerCore

## 当前接入程度

只读核对了 enderLuoxh/DogServerCore 默认分支 modules/plugin-runtime/src/main/java/cn/dogserver/core/ 中的 DogServerCore、WarzoneContextBridge 和 modules/WorldRulesModule，以及本地 DogServerCore 2.0.1 与 DogWarzone 的公开签名。项目根未找到该核心的本地源码，不能假定默认分支与部署字节码逐行相同。

- DogServerCore.warzone() 返回 WarzoneContextBridge。isWarzoneWorld(player.getWorld()) 判断战域世界，isActive(player) 和 hasActiveSession(player) 判断活动模式。核心内部桥接通过 Bukkit ServicesManager 获取 cn.dogserver.warzone.api.WarzonePlatform，调用 isWarzoneWorld(World) 与 activeMode(Player)。已见世界规则模块使用战域判断，边界配置无法证明允许生存加成。
- 当前桥接在缺服务或反射异常时也返回 false。仅靠两个 false 无法作出生存授权。未发现能明确证明可用生存环境、区分故障并同步通知切区的现成接口。CraftisMine 不直接调用内部桥接、不复制反射、不硬编码世界。当前对接到 SPI，尚无正式提供者，默认 SERVICE_UNAVAILABLE。
- 正式变更留给 DogCore。建立有明确健康状态的只读查询，优先使用 DogWarzone 公开类型及服务。需要世界、活动会话、玩法切换和核心重载状态。任一战域条件成立返回 WARZONE。仅在服务健康且明确列入生存白名单、无战域会话时返回 SURVIVAL。未配置、切换中、模块重载、战域依赖缺失时返回 UNKNOWN 或注销服务。禁止将旧桥接 false 直接转成 SURVIVAL。

## 类加载与生命周期

唯一契约包 cn.craftismine.api 随 CraftisMine 发布。DogCore 或消费者仅 compileOnly 引用同版契约，禁止复制源类、shade 或重定位。DogCore 在自己的 plugin.yml 增加 softdepend [CraftisMine]，将涉及 API 类型的代码隔离到可选类，确认插件启用才加载。CraftisMine 不反向依赖 DogCore。不同类加载器重复定义同名接口会导致服务查询失败。

[DogIntegration.java](../src/test/java/cn/craftismine/example/DogIntegration.java) 同时演示提供与消费。ConfirmedAreas 是示例适配点，需要 DogCore 自己实现。启动后只注册一次，注册所有者必须为已启用的 DogServerCore。主线程调用 Bukkit.getServicesManager().load(CraftisMine.class)，先判空再查 version()==1。服务注销、模块重载、插件停用前 stop()，释放旧类和监听引用。重新启用应以新接口重新建立集成。只允许一个 DogContextProvider，多个注册一律拒绝。服务所有者检查建立在受信的服务器插件之上。

- 所有调用限主线程，过期服务或异步调用抛 IllegalStateException。current 必须同步、无 I/O、无副作用、禁止回调刷新或再查策略。上下文包含当次玩家和世界 UUID，错误、错配和查询中途换服务都会拒绝。玩家离开、进出队列、实例、战域、同世界玩法切换、重载前后，先更新上下文为 UNKNOWN 或目标状态，再对相关玩家调用 api.refresh(uuid)。过渡结束再次通知。不得依靠定时检查保证切区时序。
- definitions() 返回不可变启用快照，find(id)、create(id)、identify(stack) 返回 Optional。未知或未启用 ID 不创建。create 只构造新的可变 ItemStack，不发放。identify 允许空栈，PDC 需要 craftismine:id 字符串、craftismine:revision 整数、对应底材和当前版号。缺项、冲突或旧版号拒绝，绝不按名称或模型匹配。PDC 是身份标识，管理员和其他可信插件仍需限制物品写入能力。
- policy(player, trigger) 只回答当次区域问题。ATTRIBUTE 额外属性、PASSIVE 佩戴、ACTIVE 主动、HIT 命中、SURVIVAL_SAVE 保命、CONTINUOUS 持续作用共用 Gate。ALLOWED 代表明确生存许可，WARZONE 表示战域世界或会话，UNKNOWN 表示未确认或上下文错配，SERVICE_UNAVAILABLE 表示服务缺失、冲突、停用或变更，PROVIDER_ERROR 表示查询抛错，REENTRANT 表示递归查询，OFFLINE 包含死亡。无 EQUAL 状态。不得缓存许可或将它等同于装备有效。
- refresh 即刻撤销本人作用并废弃待处理命中，下 tick 按实际装备复核。服务变动与配置替换统一清理。装备事件、换世界、重生、上下线和停用均处理，每 40 tick 兜底。命中在 MONITOR 忽略取消并去重，下 tick 再查最终取消状态、身份、世界、会话和策略。发送过的短暂提示由客户端自然消退。装备条按对象撤销，绝不移除其他插件的药水或装备。
- 新增效果时扩展密封 Effect、Config、Catalog 及内部 Session.Handler，在 Session 内按正确 Trigger 实时查询、按身份及槽位过滤并保存专属撤销动作。禁用公开执行方法、任意命令、常驻额外属性和原版 death_protection。任何未来数值效果上线前必须确认同世界切区通知的同步时序。当前只有提示，无真实数值逻辑。

## 旧物品边界

仅接受无本插件 PDC 的 NETHERITE_HELMET。Paper ArgumentTypes.itemPredicate 以 minecraft:custom_data 部分匹配整数 alice_halo:1 或 kei_halo:1，二者同时存在不认。分别返回 legacy:alice 或 legacy:kei，Origin.LEGACY，revision 0。原 Java 模型 archive_halo:alice、archive_halo:kei 只用于素材核对。LEGACY 不创建、不参与效果，没有写回、迁移或库存遍历。

旧物品已有的原版保命、属性以及数据包独立逻辑仍可运行，区域门禁无法拦截那些机制。正式切换前须由管理员另行核查已有组件和数据包触发源，设计战域隔离、兼容或经授权的迁移方案，避免双重触发，并完成死亡、切区及回退验证。本轮未处理这些组件。
