# rc.41 安全接入（候选）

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

## 功能证据

`YFeatureRegistry.beginEvidence(id)` 取得当前代，回调持有该 token 并以
`evidence(id, generation, stage, increment, detailCode)` 记录具体证据。
重新绑定或关闭开关后旧代作废。使用 `evidenceSnapshot` 和已有 diagnostics 输出。
阶段计数是增量，不能将引擎累计计数反复写入；注册、调用、实际效果、验证独立。

## 文件与媒体

单根 `YLocalFileSystem` 的裸 / 开头路径始终虚拟化。真实文件须传 `File.toURI().toString()`；
多根/无根使用真实绝对路径。包括 rename 目标的 canonical 路径必须位于授权根内。
这不是抵御恶意并发目录替换的 OS 沙箱，不应使用来代替 Android 权限。

MediaSessionCoordinator 使用实际播放观测；异步焦点回调应调用 `focus(generation, event)`，
主动暂停及永久焦点丢失清除恢复许可，后台与锁屏环境在切集时保留。
该组件不主动替官方播放器申请焦点或绕过系统暂停。

## 待验证

Android 29/35 构建、模拟器、Maven/AAR/ABI 和 arm64 LSPosed 真机验证需要完成后才可提升为稳定 SDK。
UI 清理的宿主模型/容器规则、异步暂停业务归因、全量配置迁移依然由消费方实现；
未来继续完善多成员合同调度及通用 UI 清理组合，不能声称已经完成所有 rc.42–rc.49 规划。
