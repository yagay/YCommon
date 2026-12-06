# Domain boundary

Removed source files (consumer-owned):
- common-hook/src/main/kotlin/com/yagay/xhongguo/hooks/audio/NativeFocusOwnershipCore.kt
- common-hook/src/main/kotlin/com/yagay/xhongguo/hooks/audio/RecoveryCommandReservation.kt
- common-hook/src/main/kotlin/com/yagay/xhongguo/hooks/media/ObservedMetadataCache.kt
- common-hook/src/main/kotlin/com/yagay/xhongguo/hooks/playback/NativeHolderStateCore.kt
- common-hook/src/main/kotlin/com/yagay/xhongguo/hooks/playback/PlaybackEventRouter.kt
- common-hook/src/main/kotlin/com/yagay/xhongguo/hooks/playback/PlaybackStateCore.kt
- common-hook/src/main/kotlin/com/yagay/xhongguo/hooks/quality/QualityCorrectionBudget.kt
- common-hook/src/main/kotlin/com/yagay/xhongguo/hooks/media/LatestMediaPublication.kt
- common-hook/src/main/kotlin/com/yagay/xhongguo/hooks/media/MediaPresentationCore.kt
- common-hook/src/main/kotlin/com/yagay/xhongguo/hooks/media/MediaTimelineProjection.kt
- common-hook/src/main/kotlin/com/yagay/xhongguo/hooks/playback/episode/EpisodeNavigationTransaction.kt
- common-hook/src/main/kotlin/com/yagay/xhongguo/hooks/presentation/DisplayLeaseCore.kt
- common-hook/src/main/kotlin/com/yagay/xhongguo/hooks/presentation/background/BackgroundRecoveryBudget.kt
- common-hook/src/main/kotlin/com/yagay/xhongguo/hooks/presentation/render/FixedHostGeometry.kt
- common-hook/src/main/kotlin/com/yagay/xhongguo/hooks/presentation/render/ManagerHostLeaseCore.kt
- common-hook/src/main/kotlin/com/yagay/xhongguo/hooks/presentation/render/ManagerRetirementCore.kt
- common-hook/src/main/kotlin/com/yagay/xhongguo/hooks/presentation/render/RenderBaselineIdentity.kt
- common-hook/src/main/kotlin/com/yagay/xhongguo/hooks/presentation/render/ReversibleSurfaceLease.kt
- common-hook/src/main/kotlin/com/yagay/xhongguo/hooks/presentation/render/SurfaceRestorationCore.kt
- common-hook/src/main/kotlin/com/yagay/xhongguo/hooks/quality/QualityBindingCore.kt
- common-hook/src/main/kotlin/com/yagay/xhongguo/hooks/quality/QualityHookGate.kt
- common-hook/src/main/kotlin/com/yagay/xhongguo/hooks/quality/QualityPolicyCore.kt
- common-hook/src/main/kotlin/com/yagay/xhongguo/hooks/timeline/TimelineLayoutEngine.kt
- common-hook/src/main/kotlin/com/yagay/xhongguo/hooks/media/MediaProjectionIdentity.kt
- common-hook/src/main/kotlin/com/yagay/xhongguo/hooks/presentation/render/ExtraOutputClaims.kt
- common-hook/src/main/kotlin/com/yagay/xhongguo/hooks/presentation/render/RenderVerificationController.kt
- common-hook/src/main/kotlin/com/yagay/xhongguo/hooks/presentation/render/VideoRenderPolicy.kt
- common-hook/src/main/kotlin/com/yagay/xhongguo/hooks/audio/AudioResumeAuthority.kt
- common-hook/src/main/kotlin/com/yagay/xhongguo/hooks/shared/ConfirmedVideoIdentity.kt
- common-hook/src/main/kotlin/com/yagay/hook/CommonMediaPlaybackState.kt
- common-hook/src/main/kotlin/com/yagay/hook/CommonArtworkLoader.kt
- common-hook/src/main/kotlin/com/yagay/hook/CommonHostOwnership.kt
- common-hook/src/main/java/com/yagay/hook/PlaybackSample.java

Kept geometry math, generic state revision, retry/callback/ownership, task scheduling, reflection and layout primitives only where their contracts have no player semantics. New domain-specific APIs are not admitted into base AARs. Use host capability declarations; unknown capabilities must not be advertised as effective. Existing fixed four-route catalog is an optional standard shell; SharedNavigation accepts 2–5 caller-declared routes. New typed schema is independent of legacy widget draft serialization.
