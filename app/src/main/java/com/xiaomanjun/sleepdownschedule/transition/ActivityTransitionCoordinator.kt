package com.xiaomanjun.sleepdownschedule.transition

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.util.Log
import com.xiaomanjun.sleepdownschedule.BuildConfig
import com.xiaomanjun.sleepdownschedule.R
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Unified control plane. Existing Morph/depth renderers remain the visual implementation. */
object ActivityTransitionCoordinator {
    private const val LogTag = "ActivityTransition"
    private val installed = AtomicBoolean(false)
    private val legacyBackend = LegacyTransitionBackend()
    private val nativeBackend: TransitionBackend = SharedViewKitBackend(
        onOneWayOpenFinished = ::finishOneWayOpen,
    )

    fun install(application: Application) {
        if (!installed.compareAndSet(false, true)) return
        application.registerActivityLifecycleCallbacks(
            object : Application.ActivityLifecycleCallbacks {
                override fun onActivityResumed(activity: Activity) = Unit

                override fun onActivityDestroyed(activity: Activity) {
                    nativeBackend.onActivityDestroyed(activity)
                    if (activity.isFinishing) {
                        val id = activity.intent.transitionSessionIdOrNull()
                        val session = TransitionPayloadStore.session(id)
                        if (session != null &&
                            !(session.hasReachedNativeRunning &&
                                session.currentState == TransitionSessionState.Closing)
                        ) {
                            session.moveTo(TransitionSessionState.Cancelled)
                            TransitionPayloadStore.remove(id)
                        }
                    }
                }

                override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit
                override fun onActivityStarted(activity: Activity) = Unit
                override fun onActivityPaused(activity: Activity) = Unit
                override fun onActivityStopped(activity: Activity) = Unit
                override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
            }
        )
    }

    suspend fun open(
        activity: Activity,
        routeId: TransitionRouteId,
        intent: android.content.Intent,
        payload: TransitionPayload? = null,
        prepareLegacy: (suspend (TransitionPayload) -> TransitionPayload)? = null,
        launchActivity: (android.content.Intent, Bundle?) -> Unit = activity::startActivity,
    ): TransitionLaunchResult = withContext(Dispatchers.Main.immediate) {
        val route = TransitionRouteCatalog.get(routeId)
        validateDestination(route, intent)
            ?.let { reason ->
            val failed = TransitionPayloadStore.create(routeId, payload)
            failed.moveTo(TransitionSessionState.Failed)
            log(failed, "coordinator", "rejected", reason)
            TransitionPayloadStore.remove(failed.id)
            return@withContext TransitionLaunchResult.Failed(failed.id, reason)
        }
        val parentId = payload?.parentSessionId ?: activity.activeTransitionSessionIdOrNull()
        val landscape = activity.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val normalizedPayload = if (landscape) payload?.copy(
            openingAnchor = null, returnAnchorProvider = null,
            backgroundBitmap = null, legacyBlurredBackground = null, parentSessionId = parentId,
            openingSourceView = null, openingSourceWindow = null,
        ) else payload?.copy(parentSessionId = parentId)
        val session = TransitionPayloadStore.create(routeId, normalizedPayload, parentId)
        intent.putTransitionIdentity(session)
        val legacyRequest = TransitionOpenRequest(activity, intent, route, session, normalizedPayload, launchActivity)
        val hasLiveSource = normalizedPayload?.openingSourceView?.isLiveTransitionSource(activity) == true
        val returnAnchorReady = if (!route.requiresReturnAnchor) {
            true
        } else {
            runCatching {
                normalizedPayload?.returnAnchorProvider?.resolve()?.let {
                    it.isValid || (hasLiveSource && it.hasBounds)
                } == true
            }
                .getOrDefault(false)
        }
        val nativeDestination = route.nativeDestinationClassName
        val nativeAllowed = TransitionFeatureGate.allowsSharedViewKit(route)
        val openingAnchorReady = !route.requiresOpeningAnchor || normalizedPayload?.openingAnchor?.let {
            it.isValid || (hasLiveSource && it.hasBounds)
        } == true
        val nativeEligible = !landscape && nativeAllowed &&
            (!route.requiresLiveSourceView || hasLiveSource) &&
            openingAnchorReady && returnAnchorReady && nativeDestination != null
        if (nativeEligible) {
            session.moveTo(TransitionSessionState.SourceReady)
            val nativeIntent = android.content.Intent(intent).setClassName(
                activity.packageName, checkNotNull(nativeDestination)
            ).also { it.putTransitionIdentity(session) }
            val nativeRequest = legacyRequest.copy(intent = nativeIntent)
            when (val native = nativeBackend.open(nativeRequest)) {
                TransitionBackendOpenResult.Started -> {
                    return@withContext TransitionLaunchResult.NativeRegistered(session.id)
                }
                is TransitionBackendOpenResult.Rejected -> {
                    log(session, nativeBackend.name, "fallback", native.reason)
                    // Never start Legacy while another native leash is moving: that would open a
                    // second destination on top of the in-flight system animation.
                    if (native.reason == SharedViewKitBackend.AnimationInProgressReason) {
                        TransitionPayloadStore.remove(session.id)
                        return@withContext TransitionLaunchResult.Failed(session.id, native.reason)
                    }
                }
            }
        } else if (route.requiresLiveSourceView) {
            val reason = when {
                landscape -> "landscape"
                !nativeAllowed -> "routeDisabled"
                !hasLiveSource -> "liveSourceUnavailable"
                !openingAnchorReady -> "openingAnchorUnavailable"
                !returnAnchorReady -> "returnAnchorUnavailable"
                else -> "nativeDestinationUnavailable"
            }
            log(session, nativeBackend.name, "fallback", reason)
        }
        val legacyProfile = route.legacyProfile as? LegacyTransitionProfile.Anchored
        val useSeamlessBackdrop = legacyProfile != null && legacyProfile.profileId != AnchoredLegacyProfileId.Welcome &&
            normalizedPayload?.openingAnchor?.hasBounds == true
        val request = if (normalizedPayload != null && !landscape &&
            (prepareLegacy != null || normalizedPayload.floatingAddSource || useSeamlessBackdrop)) {
            val prepared = try {
                val visuals = when {
                    normalizedPayload.floatingAddSource -> normalizedPayload.captureLegacyFloatingAdd(activity)
                    prepareLegacy != null -> prepareLegacy(normalizedPayload)
                    else -> normalizedPayload
                }
                if (useSeamlessBackdrop && !visuals.floatingAddSource) visuals.prepareSeamlessBackdrop(activity) else visuals
            } catch (error: Exception) {
                TransitionPayloadStore.remove(session.id)
                throw error
            }
            TransitionPayloadStore.replaceOpeningVisuals(session.id, prepared)
            legacyRequest.copy(payload = prepared)
        } else legacyRequest
        launchLegacy(request)
    }

    /** Non-native routes can use an Activity Result launcher while keeping the catalog policy. */
    fun openImmediate(
        activity: Activity,
        routeId: TransitionRouteId,
        intent: android.content.Intent,
        launchActivity: ((android.content.Intent) -> Unit)? = null
    ): TransitionLaunchResult {
        val route = TransitionRouteCatalog.get(routeId)
        require(route.nativePolicy == TransitionNativePolicy.Never) {
            "Native-capable route $routeId must use suspend open()"
        }
        val session = TransitionPayloadStore.create(
            routeId = routeId,
            payload = null,
            parentSessionId = activity.activeTransitionSessionIdOrNull()
        )
        intent.putTransitionIdentity(session)
        val request = TransitionOpenRequest(activity, intent, route, session, null)
        session.moveTo(TransitionSessionState.LegacyRunning)
        return when (val result = legacyBackend.openImmediate(request, launchActivity ?: { activity.startActivity(it) })) {
            TransitionBackendOpenResult.Started -> {
                session.moveTo(TransitionSessionState.Open)
                TransitionPayloadStore.remove(session.id)
                TransitionLaunchResult.LegacyStarted(session.id)
            }
            is TransitionBackendOpenResult.Rejected -> {
                session.moveTo(TransitionSessionState.Failed)
                TransitionPayloadStore.remove(session.id)
                TransitionLaunchResult.Failed(session.id, result.reason)
            }
        }
    }

    fun requestNativeClose(activity: Activity, sessionId: TransitionSessionId?): Boolean {
        val session = TransitionPayloadStore.session(sessionId) ?: return false
        return nativeBackend.requestClose(activity, session)
    }

    fun beginLegacyClose(sessionId: TransitionSessionId?) {
        TransitionPayloadStore.session(sessionId)?.moveTo(TransitionSessionState.Closing)
    }

    fun markOpen(sessionId: TransitionSessionId?) {
        val session = TransitionPayloadStore.session(sessionId) ?: return
        if (session.moveFrom(TransitionSessionState.LegacyRunning, TransitionSessionState.Open)) {
            finishOneWayOpen(session)
        }
    }

    internal fun finishOneWayOpen(session: TransitionSession) {
        if (TransitionRouteCatalog.get(session.routeId).oneWay && session.moveTo(TransitionSessionState.Finished)) {
            TransitionPayloadStore.remove(session.id)
        }
    }

    fun finishAfterLegacy(activity: Activity, sessionId: TransitionSessionId?) {
        val sourcePayload = TransitionPayloadStore.payload(sessionId)
        val source = sourcePayload?.takeIf { it.floatingAddSource }?.openingSourceView
            as? LiveTransitionSourceView
        val owner = (source?.context as? Activity)?.takeUnless { it.isFinishing || it.isDestroyed }
        val releaseReturnCover = if (source?.hiddenForLegacyMorph == true && owner != null) {
            runCatching { sourcePayload?.returnAnchorProvider?.resolve() }.getOrNull()
                ?.let(owner::attachOpeningSourceSnapshotHandoff)
        } else null
        val routeId = TransitionPayloadStore.session(sessionId)?.routeId
            ?: activity.intent.transitionRouteIdOrNull()
        val profile = routeId?.let(TransitionRouteCatalog::get)?.legacyProfile
        TransitionPayloadStore.session(sessionId)?.moveTo(TransitionSessionState.Finished)
        TransitionPayloadStore.remove(sessionId)
        activity.finish()
        if (owner != null && releaseReturnCover != null) {
            ReturnCoverHandoff(owner.window.decorView, releaseReturnCover).start()
        }
        if (profile == LegacyTransitionProfile.PlatformDefault || profile == LegacyTransitionProfile.TaskReturn) return
        if (profile is LegacyTransitionProfile.Depth) {
            if (Build.VERSION.SDK_INT < 34) {
                @Suppress("DEPRECATION")
                activity.overridePendingTransition(profile.closeEnterAnimation, profile.closeExitAnimation)
            }
            return
        }
        @Suppress("DEPRECATION")
        activity.overridePendingTransition(0, 0)
    }

    /** Called before super.onCreate so the destination can recognize its matching native session. */
    fun prepareDestinationBeforeOnCreate(activity: Activity): Boolean {
        val session = TransitionPayloadStore.session(activity.intent.transitionSessionIdOrNull())
        val routeId = session?.routeId ?: activity.intent.transitionRouteIdOrNull() ?: return false
        val route = TransitionRouteCatalog.get(routeId)
        val profile = route.legacyProfile
        if (profile is LegacyTransitionProfile.Depth && Build.VERSION.SDK_INT >= 34) {
            activity.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_OPEN,
                profile.openEnterAnimation, profile.openExitAnimation)
            activity.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE,
                profile.closeEnterAnimation, profile.closeExitAnimation)
        }
        if (session == null) return false
        val payload = TransitionPayloadStore.payload(session.id)
        if (session.currentState == TransitionSessionState.LegacyRunning &&
            (profile is LegacyTransitionProfile.Anchored || profile == LegacyTransitionProfile.Page)
        ) {
            if (payload?.openingAnchor != null && payload.backgroundBitmap == null) {
                activity.setTheme(R.style.AppTheme_TranslucentMorph)
            }
            if (Build.VERSION.SDK_INT >= 34) {
                activity.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_OPEN, 0, 0)
                activity.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE, 0, 0)
            }
        }
        val candidate = route.destinationWindowPolicy ==
            TransitionDestinationWindowPolicy.OpaqueNativeCandidate &&
            session.currentState in setOf(
                TransitionSessionState.NativeRegistered,
                TransitionSessionState.NativeRunning
            )
        return candidate
    }

    /**
     * Installs the destination underlay before Compose draws its first frame.
     *
     * Bitmap-backed routes keep their captured frame. Snapshot-free anchored routes keep the
     * source Activity as the transparent lower window. A Compose Backdrop cannot sample across
     * two Android windows, and OEM blur-behind implementations can return a black buffer, so real
     * depth blur is owned by the captured-frame renderer when a route supplies one.
     */
    fun installDestinationWindowBackground(activity: Activity) {
        val id = activity.intent.transitionSessionIdOrNull()
        val session = TransitionPayloadStore.session(id) ?: return
        if (session.currentState !in setOf(
                TransitionSessionState.NativeRegistered,
                TransitionSessionState.NativeRunning,
                TransitionSessionState.Open,
                TransitionSessionState.LegacyRunning
            )
        ) return
        val payload = TransitionPayloadStore.payload(id) ?: return
        val background = payload.backgroundBitmap
        if (routeUsesNativeWindow(session) && session.currentState != TransitionSessionState.LegacyRunning) return
        if (background != null) {
            activity.window.setBackgroundDrawable(BitmapDrawable(activity.resources, background))
            return
        }

        val route = TransitionRouteCatalog.get(session.routeId)
        if (route.legacyProfile !is LegacyTransitionProfile.Anchored || payload.openingAnchor == null) {
            return
        }

        activity.window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
        activity.window.decorView.setBackgroundColor(android.graphics.Color.TRANSPARENT)
        if (route.oneWay && Build.VERSION.SDK_INT >= 30) activity.setTranslucent(true)
    }

    private fun routeUsesNativeWindow(session: TransitionSession): Boolean =
        TransitionRouteCatalog.get(session.routeId).destinationWindowPolicy ==
            TransitionDestinationWindowPolicy.OpaqueNativeCandidate &&
            (session.hasReachedNativeRunning || session.currentState == TransitionSessionState.NativeRegistered)

    internal fun exposeLegacyUnderlay(activity: Activity, id: TransitionSessionId?) {
        if (Build.VERSION.SDK_INT >= 30) activity.setTranslucent(true)
        val bitmap = TransitionPayloadStore.payload(id)?.backgroundBitmap
        activity.window.setBackgroundDrawable(
            bitmap?.let { BitmapDrawable(activity.resources, it) } ?: ColorDrawable(android.graphics.Color.TRANSPARENT)
        )
        activity.window.decorView.setBackgroundColor(android.graphics.Color.TRANSPARENT)
    }

    /** Keep the backdrop of an in-flight page intact when Compose applies the theme. */
    internal fun usesLegacyMorphWindow(activity: Activity): Boolean {
        val session = TransitionPayloadStore.session(activity.intent.transitionSessionIdOrNull()) ?: return false
        return TransitionRouteCatalog.get(session.routeId).legacyProfile is LegacyTransitionProfile.Anchored &&
            (!routeUsesNativeWindow(session) || session.currentState == TransitionSessionState.LegacyRunning ||
                session.currentState == TransitionSessionState.Closing)
    }

    internal fun hasAnchoredMorphSession(activity: Activity): Boolean {
        val session = TransitionPayloadStore.session(activity.intent.transitionSessionIdOrNull()) ?: return false
        return TransitionRouteCatalog.get(session.routeId).legacyProfile is LegacyTransitionProfile.Anchored
    }

    private suspend fun launchLegacy(request: TransitionOpenRequest): TransitionLaunchResult {
        if (!request.session.moveTo(TransitionSessionState.LegacyRunning)) {
            request.session.moveTo(TransitionSessionState.Failed)
            TransitionPayloadStore.remove(request.session.id)
            return TransitionLaunchResult.Failed(request.session.id, "invalidLegacyState")
        }
        return when (val result = legacyBackend.open(request)) {
            TransitionBackendOpenResult.Started -> {
                log(request.session, legacyBackend.name, "started", "selected")
                TransitionLaunchResult.LegacyStarted(request.session.id)
            }
            is TransitionBackendOpenResult.Rejected -> {
                request.session.moveTo(TransitionSessionState.Failed)
                TransitionPayloadStore.remove(request.session.id)
                TransitionLaunchResult.Failed(request.session.id, result.reason)
            }
        }
    }

    private fun validateDestination(
        route: TransitionRouteSpec,
        intent: android.content.Intent
    ): String? {
        val actual = intent.component?.className ?: return "implicitInternalIntent"
        return if (actual == route.destinationClassName) null
        else "destinationMismatch:$actual"
    }

    private fun log(
        session: TransitionSession,
        backend: String,
        event: String,
        reason: String
    ) {
        if (!BuildConfig.DEBUG && !BuildConfig.SLEEPDOWN_SHARED_VIEW_KIT_TEST) return
        Log.d(
            LogTag,
            "route=${session.routeId.wireName} session=${session.id.value} " +
                "backend=$backend state=${session.currentState} event=$event reason=$reason"
        )
    }
}

/** Context-safe convenience for catalog routes that are guaranteed to use a non-native backend. */
fun Context.openRegisteredActivity(
    routeId: TransitionRouteId,
    intent: android.content.Intent,
    launchActivity: ((android.content.Intent) -> Unit)? = null
): TransitionLaunchResult? {
    val activity = findTransitionActivity()
    if (activity == null) {
        if (launchActivity != null) launchActivity(intent) else startActivity(intent)
        return null
    }
    return ActivityTransitionCoordinator.openImmediate(activity, routeId, intent, launchActivity)
}

private tailrec fun Context.findTransitionActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findTransitionActivity()
    else -> null
}

private fun Activity.activeTransitionSessionIdOrNull(): TransitionSessionId? =
    intent.transitionSessionIdOrNull()?.takeIf { TransitionPayloadStore.session(it) != null }
