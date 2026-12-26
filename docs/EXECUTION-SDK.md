# YCommon 0.14.0 — 公共执行能力

保留原有 Maven 坐标、源码接入以及 legacy AAR 的公开声明。历史版本仍能使用既有接口。
以下能力全部按需接入；没有业务应用清单，也不要求 YSuite。跨应用身份验证、权限与
实际 Hook/动作的适配仍属于消费端。普通应用不会加载 DexKit 或 LSPosed。

| API | 行为及边界 |
| --- | --- |
| `YGestureRecognizer` | 单一事件流、单/双/三击、长按、方向滑动、取消、确定性单调时钟。按需选择 maxTaps；若等待多击，首次单击需要等待窗口。 |
| `YGestureDriver` | 主线程事件与计时适配，达到长按超时即回调，无须等待 UP。消费者在权限范围内提供按键/触摸、消费策略，并在失焦/旋转/停止时 cancel 或 close。 |
| `YKeyChord` | 同一授权事件流中的明确组合键；每次按下组合触发一次，释放后重新武装。 |
| `PrivilegeCoordinator.registerOperation` | 精确操作适配（同模式优先于宽泛适配器），返回独立租约；权限由调用方判定，不重复尝试可能已产生副作用的动作。 |
| `YCommon.ReloadableModule` / `restartModule` | 明确可重载契约、反向释放后正序启动；所有相关模块均须 opt-in。启动安全模式不被绕过。未知释放保留证据并禁止重启，须重启进程才能清理未知状态。 |
| `YConfigReplica.signalRefresh` / `YAndroidConfig.watchedReplica` | 合并通知并读取原权威单写者文件；Android 私有目录 FileObserver 配合轮询，处理原子重命名，不授予跨 UID 文件访问。 |
| `YDexEngine.reloadAsync` | 向调用端拥有的串行工作线程提交规则快照；原有 reload 的并发拒绝和证据验证仍有效；原生调用不保证可中断。 |
| `YModernHooks.scope` | owner-thread 逻辑 Hook 租约集合，关闭逆序释放、未知释放允许重试；不会卸载其他插件的 Hook。 |
| `PersistentTaskCoordinator.awaitIdle` | 等待真实已调度任务退出，非等待所有未注册任务；已持久化任务按照既有验证/恢复协议处理，不自动重放副作用。 |
| `YLogEngine.measure` | 生成跟踪 ID 并记录开始/结束/异常状态和耗时；调用方提供代码定义的操作 ID，不记录内容。 |
| `YDeviceCompat.capabilities` | 实际系统悬浮窗、后通知权限状态、电池豁免以及画中画、硬件探测，不根据品牌推断可用性。 |
| `YInsetPolicy.padding(...,Sides)` | 选择性边缘所有权，原本完整安全区默认保持不变。 |
| `BackupCoordinator.encryptStream/decryptStreamToFile` | 新版 YBE2 单文件流式备份，最大 64 GiB 由调用者明确给定，固定 64 KiB 块，PBKDF2-HMAC-SHA256 310000 次、AES-256-GCM、每块序号/长度认证和终止标记。完整验证后原子替换私有暂存目标；旧 YBE1 不变。 |

流式备份调用方拥有文件和业务格式；源必须是不变的已验证快照，恢复调用方仍需检查应用/业务
身份、schema、数据完整性并执行事务。不要将允许任意替换的公共文件作为恢复目标。SAF 适配器只
访问用户授权的文档；导出中断可能留下不完整文档，恢复会拒绝它。不承诺安全删除临时数据。
大数据库须按应用拥有的快照/事务接口封装。未实现增量快照存储或跨设备自动合并。

## 验证

JVM regression covers timing/cancellation, exact operation lease identity, dependency reload and uncertain release,
event-triggered config application, authenticated streaming tampering/truncation/wrong password, and old ABI.
CI also checks AARs, Maven module ownership, native adapter unit tests, managed templates and API 29/35 fixtures.

The 0.14.0 SDK remains experimental. A 1.0.0 stable designation requires a versioned full SDK API/ABI
baseline and real-device integration evidence for LSPosed, Root, Shizuku, OEM power and Android lifecycle.
No automatic dependency pin updates or tag/release creation.
