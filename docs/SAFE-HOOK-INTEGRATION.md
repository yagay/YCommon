# rc.41–rc.46 安全接入（候选）

适用于独立 App 和 LSPosed API 102 模块。先固定 SDK 版本和 commit，保留
`common-build/abi-v1-rc40` 基线。不要在同一进程并行使用旧版物理 Hook 注册器。

## Hook 合同

- 继续使用 `YModernHooks.dexInstaller` 做只读观察。需要修改时使用
  `YModernHooks.dexMutationInstaller(Phase.BEFORE/AFTER, priority)`、`YDexEngine<HookMutation>`，
  或直接使用 `subscribeMutation`。
- BEFORE: `setArg` / `replaceArgs` / `suppress`；AFTER: `replaceResult`。
  类型不兼容或错误阶段会抛出异常，由已有 NativeInvocationBoundary 隔离。
  仅使用已验证的官方类型；禁止抑制构造器；不得传入第二个接收者、直接调用原方法或跨线程持有草稿。
- 每个逻辑规则在独立草稿检查点运行；可恢复错误撤销该规则的参数/返回值编辑。
  回滚是浅层的，必须通过新模型替换而不是原地修改共享宿主对象。回调返回 true 仅代表**显式效果证据**，
  不能因为计划修改或注册而返回 true。实际验证由应用提供。
- 动态候选仍遵循两个独立结构特征、唯一获胜距离及运行时验证；
  结构符合但类尚不可加载，整个合同 DEFERRED，不从剩余候选中猜测。
  AMBIGUOUS 与 MISSING 独立。按应用拥有的 worker 有界重试。
  close 抛出 RELEASE_FAILED 后必须保留引擎实例重试，或重启进程；禁止立即再安装。
- `YModernModule.acceptsEarlyTarget` 默认 false，覆盖后才进入 `onTargetLoaded`。
  业务覆盖 `acceptsTarget`，过滤目标、进程、沙箱，保留早期与 ready ClassLoader 的独立验证。

## 合同组与动态清理（rc.42）

- `VerifiedGroup.activate` 先验证完整成员集合，再进行注册，每个逻辑 Hook 在全部成功前保持关闭。
  失败逆序撤销，未知释放保留原激活对象并阻止再次激活。调用者在同一个拥有者线程关闭。
  `YModernHooks.subscribeMutationGroup` 将该合同组连接现有物理注册器，无需新注册引擎。
- `CommonSelectionPlan.applyPolicy` 支持 BLOCK_LIST 和 ALLOW_ONLY；未识别行及保护行保持原位，
  候选溢出或不允许空列表时直接返回原列表。一次提取业务身份，有界排序；仅明确过滤或排序返回 CHANGED。
  可用于菜单、导航、数据模型等，目标应用的具体身份和保护规则由消费方定义。
- `tools/ycommon_migrate.py` 从 common-version.json 读取当前版本，检查描述符、Maven 版本、
  已知 API 102 依赖版本与模块选择。静态报告不能代替 Gradle Doctor 或真机测试。

## 功能证据

`YFeatureRegistry.beginEvidence(id)` 取得当前代，回调持有该 token 并以
`evidence(id, generation, stage, increment, detailCode)` 记录具体证据。
重新绑定或关闭开关后旧代作废。使用 `evidenceSnapshot` 和已有 diagnostics 输出。
阶段计数是增量，不能将引擎累计计数反复写入；注册、调用、实际效果、验证独立。

## 扫描预算及配置投递（rc.43）

- `YDexEngine.configureScanBudget(maxMillis)` 为下一次 reload/repair 的共享扫描会话设定预算。
  超时结果不会注册；记录 DEFERRED，消费方可在合适的 worker 时机重试。
  零表示保留原行为；不可把 JNI 的墙钟预算误解为可中止 JNI。
- 跨进程配置运输由宿主认证；`YConfigDelivery.beginAttempt(revision)` 返回本地尝试身份。
  针对同一个 revision，只有前一尝试明确失败后才可重试。异步 delivered/applied/failed 必须携带
  原尝试对象，旧尝试及仅 revision 的回调不能确认新尝试。调用方控制重试节奏和次数。

## 文件与媒体

单根 `YLocalFileSystem` 的裸 / 开头路径始终虚拟化。真实文件须传 `File.toURI().toString()`；
多根/无根使用真实绝对路径。包括 rename 目标的 canonical 路径必须位于授权根内。
这不是抵御恶意并发目录替换的 OS 沙箱，不应使用来代替 Android 权限。

MediaSessionCoordinator 使用实际播放观测；异步焦点回调应调用 `focus(generation, event)`，
主动暂停及永久焦点丢失清除恢复许可，后台与锁屏环境在切集时保留。
该组件不主动替官方播放器申请焦点或绕过系统暂停。

## 多角色 DEX 合同（rc.44）

在应用自有 worker 中使用一个 `DexCore`，为每个角色指定独立 Query/Policy，再调用
`resolveRoles(roles, perRoleLimit, groupMargin, maxNodes, relationship)`。relationship 必须
证明多个候选之间的真实结构联系，例如 APK 中的调用图、字段关系及共同所有者；同类名或同文案不是充分证据。
搜索按整组得分选择唯一领先组，仍要求每个成员满足独立结构类别和最低分。重复定义、冲突角色、
歧义、组合预算用尽均不能返回成员。扫描超时或中断直接拒绝。
匹配后调用 `DexRoleResolver.materializeRoles`，逐角色检查方法类型和整组运行时契约。
ClassNotFoundException 应记录 DEFERRED、由 worker 在目标 ClassLoader ready 后有界重试；
不要取其他角色或较低分合同替换。可直接调用 `YModernHooks.subscribeDexRoleGroup`，传入发现结果、角色运行时验证器、整组验证器及完全匹配的角色动作表；
它复用 `subscribeMutationGroup`，完整安装后激活。任一成员达到异常隔离阈值即整组关闭逻辑 gate，
由拥有者线程逆序释放；在途原调用不强行中止。不另注册物理引擎，不缓存未经完整验证的组。
规则生成由消费方负责；单角色继续使用 YDexEngine。

## 多角色指纹缓存（rc.45）

`DexRoleDiscovery` 是可选的 owner worker 门面：传入 ProjectAdapter、Backend、已有
DexCache 及 Contract（角色列表、revision、组合/匹配限额）。discover 返回 SCAN/CACHE、
完整发现结果及运行时验证方法。只有结构匹配并且整组反射验证通过后才写入原子缓存。
独立 scope 命名空间、APK/后端/合同 revision/角色 ID/策略/预算参数参与指纹；
不以官方版本作功能开关。搜索或关联/验证器语义变化必须由消费方提高 revision。
命中时重查角色政策、结构关系和实际方法合同；ClassNotFoundException 仍应 DEFERRED，
不使用其他组替代。失效合同重新扫描；强制扫描失败不继承旧缓存。
使用既有 2048 字符记录上限，过大的组正常扫描但不缓存。缓存为 app 私有优化而非认证证据，
必须由消费方确保规则和缓存目录可信。APK 内容指纹不变不能证明未知官方行为已经生效。
最终安装可把 result 交给 subscribeDexRoleGroup 再次运行时验证，只有完整组生效后记录注册证据。

## 整树模型清理（rc.44）

`CommonTreeCleanup.plan` 适用不可变 UI 模型树（不是任意 Android View 树）。
适配器提供子节点、未知/保护身份、已验证可删目标、已验证可随子节点清空的容器和纯重建函数。
只删明确目标；受保护或未知的分支不访问清理规则，父目标也不得吞掉保护后代。
根清空、超过节点/深度预算、循环、共享节点、重建类型/子列表不符或适配器异常时返回原根。
`CHANGED` 只代表计划有实际差异；只有消费方将新根交给官方渲染且观察实际效果，
才能记录功能 EFFECT/VERIFIED。没有验证的广告壳/关闭叉不能按祖先猜测隐藏。
适配器不得修改输入对象，重建必须是纯函数；此 API 不是任意副作用的回滚机制。
列表仍复用 CommonSelectionPlan，容器树不重复实现白名单。至少验证完整根和保护规则后接入。

## 生命周期播放保护（rc.44）

`MediaSessionCoordinator.protection()` 提供会话内的 PlaybackProtection，也可独立用于已有
PlaybackStateCore：在已确认新播放会话时 select(严格递增的 generation)，实际播放器回调 observe，
并将所有环境/用户意图/焦点事件接入同一状态机。未确认开始播放不得提前声称 playing。
在确认的后台过渡 **之前** 调用 beginBackground，取得 Transition；在已明确属于该过渡的
生命周期暂停安排处调用 captureLifecycle，携带得到的 PauseTicket 穿过异步任务，
真正调用播放器 pause/stop 的统一入口检查 decisionReport。仅 BLOCK_LIFECYCLE 允许抑制经验证的生命周期暂停。
Unknown、用户、媒体按钮、音频焦点、安全/错误/结束/释放/切集都允许原行为。不要把未知调用栈标记为生命周期，
也不要拦截系统应执行的停止。禁止凭固定时间窗、当前 Activity 或后台布尔值猜测 cause。
环境确认后调用 background，回前台调用 foreground；主动暂停/焦点丢失立即撤销令牌。
rc.45 的重复 GAIN 和未变化的前台快照不再撤销当前令牌。若过渡未进入后台就被明确取消，
消费方必须调用 protection.foreground(generation)；不要依赖重复前台快照推断取消。
过期、后续会话、旧票据均不能授权抑制。setEnabled(false) 立即撤销并禁止新票据；
重新打开不补发旧票据。默认协调器预算 2 秒（构造参数可选 1–30000ms），它不是永久后台保活。
Report.reason 无内容枚举可直接附到诊断日志；真正阻止原调用才记录 EFFECT。播放器实例选择、异步任务归因、
系统音频焦点和真实官方方法的契约仍由消费方负责。旧会话回调不能通过本组件取得操作新播放器的权限。

## 配置导入（rc.44）

`YConfigStore.previewLegacy(legacySnapshot, explicitMappings)` 在内存核对允许映射的键、目标类型及重复目标，
返回 mapped/ignored 计数而不写文件；`importLegacy` 复用相同检查和文件锁、磁盘 revision CAS。
只有 revision 0 可导入，非空导入即用掉 revision 0，即使所有值相同；空映射无写入。
冲突、已初始化和竞争写者不覆盖现有值。保留未映射默认项，不读取、更改或删除旧来源。
消费方提供认证的旧偏好快照、映射、人可读的迁移提示；不自动转换未知类型，不把密钥/令牌作为普通设置迁移。
此接口用于首次迁入，不是任意旧 schema 的就地破坏性升级；既有 journal 升级须另有明确版本契约及备份。

## 版本化配置与接入合同（rc.46）

- 新应用或明确迁移后的应用使用 `YConfigStore.openVersioned(file, schema)`；
  Android 使用 `YAndroidConfig.versionedWriter`，存储目录独立于旧 journal。
  旧配置通过认证的快照和显式 `importLegacy` 映射迁入独立路径，旧来源不修改。
- Schema 身份含 ID、版本、默认值及类型；新增字段可使用默认值，同名同类型自动保留，
  删除/重命名/类型转换必须通过 SchemaStep 明确声明。预览仅返回计数及 revision。
  转换函数必须纯且确定；最多 32 步，全部验证后一次提交。
- `upgradeSchema(expectedRevision, steps)` 通过文件锁/CAS 原子切换，并备份迁移前的
  完整快照。提交后旧 writer 退役，重新使用目标 Schema 打开。重试必须重新读取 revision。
- `rollbackSchema(expectedRevision, target, confirmed)` 仅回滚到当前 epoch 的确切备份；
  明确确认会丢弃切换后修改的值，revision 与 epoch 始终递增。正常同代设置仍可使用 restorePrevious。
  当前 journal 损坏或丢失时，版本化旧 writer 不得猜测恢复；保留原文件并由拥有者进行独立恢复。
  备份保留最近一次 Schema 转换；崩溃可能留下未提交的孤立备份，不作为恢复凭证。
- 版本化 replica 需传入认证拥有者的 expectedEpoch；旧代，即便同名 Schema 被回滚，
  也拒绝继续应用。拥有者切换完成后关闭旧 replica/worker 并重新创建。
- 统一 SDK 元数据的 profiles/moduleDependencies/lsposedApiVersion；Gradle Doctor
  审核实际编译和运行时解析结果，框架 API 仅允许 compileOnly，拒绝错误模块及版本。
  `tools/ycommon_migrate.py --json` 提供 suggested.descriptor（SDK 部分的建议，并非自动覆盖现有插件描述符）。
  静态报告不能代替 Gradle 解析或真实设备验证。

## 待验证

Android 29/35 构建、模拟器、Maven/AAR/ABI 和 arm64 LSPosed 真机验证需要完成后才可提升为稳定 SDK。
UI 清理的宿主模型/容器规则、异步暂停业务归因、组结构证据与配置映射依然由消费方实现；
还需要独立插件实际迁移与完整真机接入验证；历史 journal 仍须显式导入，不自动覆写。
