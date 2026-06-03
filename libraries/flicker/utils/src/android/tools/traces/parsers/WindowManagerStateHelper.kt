/*
 * Copyright (C) 2023 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package android.tools.traces.parsers

import android.app.ActivityTaskManager.INVALID_STACK_ID
import android.app.Instrumentation
import android.app.WindowConfiguration
import android.app.WindowConfiguration.ACTIVITY_TYPE_UNDEFINED
import android.app.WindowConfiguration.activityTypeToString
import android.app.WindowConfiguration.windowingModeToString
import android.graphics.Region
import android.os.SystemClock
import android.os.Trace
import android.tools.Rotation
import android.tools.io.WINSCOPE_EXT
import android.tools.traces.Condition
import android.tools.traces.ConditionsFactory
import android.tools.traces.DeviceStateDump
import android.tools.traces.LOG_TAG
import android.tools.traces.WaitCondition
import android.tools.traces.component.ComponentNameMatcher.Companion.BUBBLE
import android.tools.traces.component.ComponentNameMatcher.Companion.IME
import android.tools.traces.component.ComponentNameMatcher.Companion.LAUNCHER
import android.tools.traces.component.ComponentNameMatcher.Companion.POPUP_WINDOW
import android.tools.traces.component.ComponentNameMatcher.Companion.SNAPSHOT
import android.tools.traces.component.ComponentNameMatcher.Companion.SPLASH_SCREEN
import android.tools.traces.component.ComponentNameMatcher.Companion.SPLIT_DIVIDER
import android.tools.traces.component.ComponentNameMatcher.Companion.TRANSITION_SNAPSHOT
import android.tools.traces.component.IComponentMatcher
import android.tools.traces.component.ILayerMatcher
import android.tools.traces.component.IWindowMatcher
import android.tools.traces.getCurrentStateDump
import android.tools.traces.surfaceflinger.LayerTraceEntry
import android.tools.traces.surfaceflinger.LayersTrace
import android.tools.traces.wm.Activity
import android.tools.traces.wm.WindowManagerState
import android.tools.traces.wm.WindowManagerTrace
import android.tools.traces.wm.WindowState
import android.util.Log
import android.view.Display
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.function.Predicate
import java.util.function.Supplier

/** Helper class to wait on [WindowManagerState] or [LayerTraceEntry] conditions */
open class WindowManagerStateHelper
@JvmOverloads
constructor(
    /** Instrumentation to run the tests */
    private val instrumentation: Instrumentation = InstrumentationRegistry.getInstrumentation(),
    private val clearCacheAfterParsing: Boolean = true,
    private val ignoreLayersInVirtualDisplay: Boolean = true,
    /** Predicate to supply a new UI information */
    private val deviceDumpSupplier: Supplier<DeviceStateDump> = Supplier {
        getCurrentStateDump(
            clearCacheAfterParsing = clearCacheAfterParsing,
            ignoreLayersInVirtualDisplay = ignoreLayersInVirtualDisplay,
        )
    },
    /** Number of attempts to satisfy a wait condition */
    private val numRetries: Int = DEFAULT_RETRY_LIMIT,
    /** Interval between wait for state dumps during wait conditions */
    private val retryIntervalMs: Long = DEFAULT_RETRY_INTERVAL_MS,
) {
    private var internalState: DeviceStateDump? = null

    /** Queries the supplier for a new device state */
    val currentState: DeviceStateDump
        get() {
            if (internalState == null) {
                internalState = deviceDumpSupplier.get()
            } else {
                StateSyncBuilder().withValidState().waitFor()
            }
            return internalState ?: error("Unable to fetch an internal state")
        }

    protected open fun updateCurrState(value: DeviceStateDump) {
        internalState = value
    }

    /**
     * @param componentMatcher Components to search
     * @return a [WindowState] from the current device state matching [componentMatcher], or null
     *   otherwise
     */
    fun getWindow(componentMatcher: IWindowMatcher): WindowState? {
        return this.currentState.wmState.windowStates.firstOrNull {
            componentMatcher.windowMatchesAnyOf(it)
        }
    }

    /**
     * @param componentMatcher Components to search
     * @return The frame [Region] a [WindowState] matching [componentMatcher]
     */
    fun getWindowRegion(componentMatcher: IWindowMatcher): Region =
        getWindow(componentMatcher)?.frameRegion ?: Region()

    /** Factory function to create a new [StateSyncBuilder] object from a state helper */
    fun StateSyncBuilder(): StateSyncBuilder = StateSyncBuilder(deviceDumpSupplier)

    /**
     * Class to build conditions for waiting on specific [WindowManagerTrace] and [LayersTrace]
     * conditions
     */
    inner class StateSyncBuilder(private val deviceDumpSupplier: Supplier<DeviceStateDump>) {
        private val conditionBuilder = createConditionBuilder()
        private var lastMessage = ""
        private val failureDumpFiles = mutableListOf<String>()

        private fun createConditionBuilder(): WaitCondition.Builder<DeviceStateDump> =
            WaitCondition.Builder(numRetries) { deviceDumpSupplier.get() }
                .onStart { Trace.beginSection(it) }
                .onEnd { Trace.endSection() }
                .onSuccess { updateCurrState(it) }
                .onFailure { dump ->
                    if (dump != null) {
                        updateCurrState(dump)
                    }
                    val perfettoDump = DeviceDumpParser.lastPerfettoTraceData

                    if (perfettoDump.isNotEmpty()) {
                        val file =
                            File(
                                instrumentation.context.filesDir,
                                "wait_condition_failure_${System.currentTimeMillis()}.$WINSCOPE_EXT",
                            )
                        file.writeBytes(perfettoDump)
                        DeviceDumpParser.retainedDumpFiles.add(file)
                        failureDumpFiles.add(file.name)
                        Log.e(LOG_TAG, "Saved perfetto dump on failure to ${file.absolutePath}")
                    }
                }
                .onLog { msg, isError ->
                    lastMessage = msg
                    if (isError) {
                        Log.e(LOG_TAG, msg)
                    } else {
                        Log.d(LOG_TAG, msg)
                    }
                }
                .onRetry { SystemClock.sleep(retryIntervalMs) }

        /**
         * Adds a new [condition] to the list
         *
         * @param condition to wait for
         */
        fun add(condition: Condition<DeviceStateDump>): StateSyncBuilder = apply {
            conditionBuilder.withCondition(condition)
        }

        /**
         * Adds a new [condition] to the list
         *
         * @param message describing the condition
         * @param condition to wait for
         */
        @JvmOverloads
        fun add(message: String = "", condition: Predicate<DeviceStateDump>): StateSyncBuilder =
            add(Condition(message, condition))

        /**
         * Waits until the list of conditions added to [conditionBuilder] are satisfied
         *
         * @return if the device state passed all conditions or not
         */
        fun waitFor(): Boolean {
            val passed = conditionBuilder.build().waitFor()
            // Ensure WindowManagerService wait until all animations have completed
            instrumentation.waitForIdleSync()
            instrumentation.uiAutomation.syncInputTransactions()
            return passed
        }

        /**
         * Waits until the list of conditions added to [conditionBuilder] are satisfied and verifies
         * the device state passes all conditions
         *
         * @throws IllegalArgumentException if the conditions were not met
         */
        fun waitForAndVerify() {
            val success = waitFor()
            require(success) {
                buildString {
                    appendLine(lastMessage)

                    val wmState = internalState?.wmState
                    val layerState = internalState?.layerState

                    if (wmState != null) {
                        appendLine("Last checked WM state at ${wmState.timestamp}.")
                    }
                    if (layerState != null) {
                        appendLine("Last checked layer state at ${layerState.timestamp}.")
                    }
                    if (failureDumpFiles.isNotEmpty()) {
                        appendLine(
                            "See failure dumps in test artifacts: " +
                                failureDumpFiles.joinToString()
                        )
                    }
                }
            }
        }

        /**
         * Waits for an app matching [componentMatcher] to be visible, in full screen, and for
         * nothing to be animating
         *
         * @param componentMatcher Components to search
         * @param displayId of the target display
         */
        @JvmOverloads
        fun withFullScreenApp(
            componentMatcher: IComponentMatcher,
            displayId: Int = Display.DEFAULT_DISPLAY,
        ) =
            withFullScreenAppCondition(componentMatcher, displayId)
                .withAppTransitionIdle(displayId)
                .add(ConditionsFactory.isLayerVisible(componentMatcher))

        /**
         * Waits for an app matching [componentMatcher] to be visible, not in full screen, and for
         * nothing to be animating
         *
         * @param componentMatcher Components to search
         * @param displayId of the target display
         */
        @JvmOverloads
        fun withFullScreenAppGone(
            componentMatcher: IWindowMatcher,
            displayId: Int = Display.DEFAULT_DISPLAY,
        ) =
            withAppTransitionIdle(displayId)
                .add(ConditionsFactory.isInFullscreenMode(componentMatcher).negate())

        /**
         * Waits for an app matching [componentMatcher] to be visible, in freeform, and for nothing
         * to be animating
         *
         * @param componentMatcher Components to search
         * @param displayId of the target display
         */
        @JvmOverloads
        fun withFreeformApp(
            componentMatcher: IComponentMatcher,
            displayId: Int = Display.DEFAULT_DISPLAY,
        ) =
            withFreeformAppCondition(componentMatcher, displayId)
                .withAppTransitionIdle(displayId)
                .add(ConditionsFactory.isLayerVisible(componentMatcher))

        /**
         * Waits until the home activity is visible and nothing to be animating
         *
         * @param displayId of the target display
         */
        @JvmOverloads
        fun withHomeActivityVisible(displayId: Int = Display.DEFAULT_DISPLAY) =
            withAppTransitionIdle(displayId)
                .withNavOrTaskBarVisible()
                .withStatusBarVisible()
                .add(ConditionsFactory.isHomeActivityVisible(displayId))
                .add(ConditionsFactory.isLauncherLayerVisible())

        /**
         * Waits until the home activity, navigation bar and taskbar are visible, and nothing to be
         * animating on a specific display
         *
         * @param displayId of the target display
         */
        @JvmOverloads
        fun withDesktopModeOnDisplay(displayId: Int = Display.DEFAULT_DISPLAY) =
            withAppTransitionIdle(displayId)
                .add(ConditionsFactory.isHomeActivityVisible(displayId))
                .add(ConditionsFactory.isNavBarWindowVisible(displayId))
                .add(ConditionsFactory.isTaskBarWindowVisible(displayId))
                .add(ConditionsFactory.isStatusBarWindowVisible(displayId))
                .add(ConditionsFactory.isImageWallpaperWindowVisible(displayId))

        /**
         * Waits until the home activity, navigation bar and status bar are no longer visible, and
         * nothing to be animating on a specific display
         *
         * @param displayId of the target display
         */
        @JvmOverloads
        fun withEmptyDisplay(displayId: Int = Display.DEFAULT_DISPLAY) =
            withAppTransitionIdle(displayId)
                .add(ConditionsFactory.isHomeActivityVisible(displayId).negate())
                .add(ConditionsFactory.isNavBarWindowVisible(displayId).negate())
                .add(ConditionsFactory.isTaskBarWindowVisible(displayId).negate())
                .add(ConditionsFactory.isStatusBarWindowVisible(displayId).negate())
                .add(ConditionsFactory.isImageWallpaperWindowVisible(displayId).negate())
                .add(ConditionsFactory.hasNoActivityOnDisplay(displayId))

        /**
         * Waits until the split-screen divider is visible and nothing to be animating
         *
         * @param displayId of the target display
         */
        @JvmOverloads
        fun withSplitDividerVisible(displayId: Int = Display.DEFAULT_DISPLAY) =
            withAppTransitionIdle(displayId).add(ConditionsFactory.isLayerVisible(SPLIT_DIVIDER))

        /**
         * Waits until the home activity is visible and nothing to be animating
         *
         * @param displayId of the target display
         */
        @JvmOverloads
        fun withRecentsActivityVisible(displayId: Int = Display.DEFAULT_DISPLAY) =
            withAppTransitionIdle(displayId)
                .add(ConditionsFactory.isRecentsActivityVisible(displayId))
                .add(ConditionsFactory.isLayerVisible(LAUNCHER))

        /**
         * Wait for specific rotation for the display with id [displayId]
         *
         * @param rotation expected. Values are [Surface#Rotation]
         * @param displayId of the target display
         */
        @JvmOverloads
        fun withRotation(rotation: Rotation, displayId: Int = Display.DEFAULT_DISPLAY) =
            withAppTransitionIdle(displayId).add(ConditionsFactory.hasRotation(rotation, displayId))

        /**
         * Waits until a [WindowState] matching [componentMatcher] has a state of [activityState]
         *
         * @param componentMatcher Components to search
         * @param activityStates expected activity states
         */
        fun withActivityState(componentMatcher: IWindowMatcher, vararg activityStates: String) =
            add(
                Condition(
                    "state of ${componentMatcher.toActivityIdentifier()} to be any of " +
                        activityStates.joinToString()
                ) {
                    activityStates.any { state ->
                        it.wmState.hasActivityState(componentMatcher, state)
                    }
                }
            )

        /**
         * Waits until the [ComponentNameMatcher.NAV_BAR] or [ComponentNameMatcher.TASK_BAR] are
         * visible (windows and layers)
         */
        fun withNavOrTaskBarVisible() = add(ConditionsFactory.isNavOrTaskBarVisible())

        /** Waits until the navigation and status bars are visible (windows and layers) */
        fun withStatusBarVisible() = add(ConditionsFactory.isStatusBarVisible())

        /**
         * Wait until neither an [Activity] nor a [WindowState] matching [componentMatcher] exist on
         * the display with id [displayId] and for nothing to be animating
         *
         * @param componentMatcher Components to search
         * @param displayId of the target display
         */
        @JvmOverloads
        fun withActivityRemoved(
            componentMatcher: IWindowMatcher,
            displayId: Int = Display.DEFAULT_DISPLAY,
        ) =
            withAppTransitionIdle(displayId)
                .add(ConditionsFactory.containsActivity(componentMatcher, displayId).negate())
                .add(ConditionsFactory.containsWindow(componentMatcher, displayId).negate())

        /**
         * Wait until the splash screen and snapshot starting windows no longer exist, no layers are
         * animating, and [WindowManagerState] is idle on display [displayId]
         *
         * @param displayId of the target display
         */
        @JvmOverloads
        fun withAppTransitionIdle(displayId: Int = Display.DEFAULT_DISPLAY) =
            withSplashScreenGone()
                .withSnapshotGone()
                .add(ConditionsFactory.isAppTransitionIdle(displayId))
                .add(ConditionsFactory.hasLayersAnimating().negate())

        /**
         * Wait until least one [WindowState] matching [componentMatcher] is not visible on display
         * with idd [displayId] and nothing is animating
         *
         * @param componentMatcher Components to search
         * @param displayId of the target display
         */
        @JvmOverloads
        fun withWindowSurfaceDisappeared(
            componentMatcher: IComponentMatcher,
            displayId: Int = Display.DEFAULT_DISPLAY,
        ) =
            withAppTransitionIdle(displayId)
                .add(ConditionsFactory.isWindowSurfaceShown(componentMatcher, displayId).negate())
                .add(ConditionsFactory.isLayerVisible(componentMatcher).negate())
                .add(ConditionsFactory.isAppTransitionIdle(displayId))

        /**
         * Wait until least one [WindowState] matching [componentMatcher] is visible on display with
         * idd [displayId] and nothing is animating
         *
         * @param componentMatcher Components to search
         * @param displayId of the target display
         */
        @JvmOverloads
        fun withWindowSurfaceAppeared(
            componentMatcher: IComponentMatcher,
            displayId: Int = Display.DEFAULT_DISPLAY,
        ): StateSyncBuilder {
            val stateSyncBuilder =
                withAppTransitionIdle(displayId)
                    .add(ConditionsFactory.isWindowSurfaceShown(componentMatcher, displayId))
            // TODO(b/450119880): Layer verification on another display is not yet supported
            if (displayId == Display.DEFAULT_DISPLAY) {
                stateSyncBuilder.add(ConditionsFactory.isLayerVisible(componentMatcher))
            }
            return stateSyncBuilder
        }

        /**
         * Wait until least one [LayerState] matching [componentMatcher] is visible
         *
         * @param componentMatcher Components to search
         */
        fun withLayerVisible(componentMatcher: ILayerMatcher) =
            add(ConditionsFactory.isLayerVisible(componentMatcher))

        /**
         * Wait until least one layer matching [componentMatcher] has [expectedRegion]
         *
         * @param componentMatcher Components to search
         * @param expectedRegion of the target surface
         * @param compareFn custom comparator to compare `visibleRegion` vs `expectedRegion`
         */
        fun withSurfaceMatchingVisibleRegion(
            componentMatcher: ILayerMatcher,
            expectedRegion: Region,
            compareFn: (Region, Region) -> Boolean = { surfaceRegion, expected ->
                surfaceRegion == expected
            },
        ) =
            add(
                Condition("surfaceRegion") {
                    val layer =
                        it.layerState.visibleLayers.firstOrNull { layer ->
                            componentMatcher.layerMatchesAnyOf(layer)
                        }
                    layer?.let { compareFn(layer.visibleRegion, expectedRegion) } ?: false
                }
            )

        /**
         * Waits until the IME window and layer are visible
         *
         * @param displayId of the target display
         */
        @JvmOverloads
        fun withImeShown(displayId: Int = Display.DEFAULT_DISPLAY) =
            withAppTransitionIdle(displayId).add(ConditionsFactory.isImeShown(displayId))

        /**
         * Waits until the [IME] layer is no longer visible.
         *
         * Cannot wait for the window as its visibility information is updated at a later state and
         * is not reliable in the trace
         *
         * @param displayId of the target display
         */
        @JvmOverloads
        fun withImeGone(displayId: Int = Display.DEFAULT_DISPLAY) =
            withAppTransitionIdle(displayId)
                .add(ConditionsFactory.isLayerVisible(IME).negate())
                .add(ConditionsFactory.isImeShown(displayId).negate())

        /**
         * Waits until a window is in PIP mode. That is:
         * - wait until a window is pinned ([WindowManagerState.pinnedWindows])
         * - no layers animating
         * - and [ComponentNameMatcher.PIP_CONTENT_OVERLAY] is no longer visible
         *
         * @param displayId of the target display
         */
        @JvmOverloads
        fun withPipShown(displayId: Int = Display.DEFAULT_DISPLAY) =
            withAppTransitionIdle(displayId).add(ConditionsFactory.hasPipWindow())

        /**
         * Checks whether [BUBBLE] is shown.
         *
         * @param displayId of the target display
         */
        @JvmOverloads
        fun withBubbleShown(displayId: Int = Display.DEFAULT_DISPLAY) =
            withAppTransitionIdle(displayId).add(ConditionsFactory.isLayerVisible(BUBBLE))

        /**
         * Checks whether [BUBBLE] is gone.
         *
         * @param displayId of the target display
         */
        @JvmOverloads
        fun withBubbleGone(displayId: Int = Display.DEFAULT_DISPLAY) =
            withAppTransitionIdle(displayId).add(ConditionsFactory.hasBubbleWindow().negate())

        /**
         * Waits until a window is no longer in PIP mode. That is:
         * - wait until there are no pinned ([WindowManagerState.pinnedWindows])
         * - no layers animating
         * - and [ComponentNameMatcher.PIP_CONTENT_OVERLAY] is no longer visible
         *
         * @param displayId of the target display
         */
        @JvmOverloads
        fun withPipGone(displayId: Int = Display.DEFAULT_DISPLAY) =
            withAppTransitionIdle(displayId).add(ConditionsFactory.hasPipWindow().negate())

        /** Waits until the [SNAPSHOT] is gone */
        fun withSnapshotGone() = add(ConditionsFactory.isLayerVisible(SNAPSHOT).negate())

        /** Waits until the [SPLASH_SCREEN] is gone */
        fun withSplashScreenGone() = add(ConditionsFactory.isLayerVisible(SPLASH_SCREEN).negate())

        /** Waits until the [TRANSITION_SNAPSHOT] is gone */
        fun withTransitionSnapshotGone() =
            add(ConditionsFactory.isLayerVisible(TRANSITION_SNAPSHOT).negate())

        /** Waits until the is no top visible app window in the [WindowManagerState] */
        @JvmOverloads
        fun withoutTopVisibleAppWindows(displayId: Int? = null) =
            add("noAppWindowsOnTop[display=$displayId]") {
                val topVisible =
                    if (displayId == null) it.wmState.topVisibleAppWindow
                    else it.wmState.getTopVisibleAppWindow(displayId)
                topVisible == null
            }

        /** Waits until the keyguard is showing */
        fun withKeyguardShowing() = add("withKeyguardShowing") { it.wmState.isKeyguardShowing }

        /** Waits until the given app is the top visible app window. */
        @JvmOverloads
        fun withTopVisibleApp(
            componentMatcher: IWindowMatcher,
            displayId: Int? = null,
        ): StateSyncBuilder {
            return add(
                "withTopVisibleApp[${componentMatcher.toWindowIdentifier()}, display=$displayId]"
            ) {
                val topVisible =
                    if (displayId == null) it.wmState.topVisibleAppWindow
                    else it.wmState.getTopVisibleAppWindow(displayId)
                return@add topVisible != null && componentMatcher.windowMatchesAnyOf(topVisible)
            }
        }

        /**
         * Adds a condition to check if the top visible application windows match the given matchers
         * in order.
         *
         * This function verifies that the top visible app windows (`wmState.visibleAppWindows`)
         * match the provided `IWindowMatcher` instances in the order they are specified. It
         * ensures there are enough visible windows and that each window matches its corresponding
         * matcher.
         */
        fun withTopVisibleApps(vararg matchers: IWindowMatcher): StateSyncBuilder =
            withTopVisibleApps(*matchers, displayId = null)

        /**
         * Adds a condition to check if the top visible application windows match the given matchers
         * in order on a specific display.
         *
         * This function verifies that the top visible app windows match the provided
         * `IWindowMatcher` instances in the order they are specified. It ensures there are
         * enough visible windows and that each window matches its corresponding matcher.
         */
        fun withTopVisibleApps(
            vararg matchers: IWindowMatcher,
            displayId: Int? = null,
        ): StateSyncBuilder {
            return add("withTopVisibleApps[display=$displayId]") {
                val visibleAppWindows =
                    if (displayId == null) it.wmState.visibleAppWindows
                    else it.wmState.getVisibleAppWindows(displayId)

                val visibleApps =
                    visibleAppWindows.filter { appWindow ->
                        TOP_APPS_IGNORE_MATCHERS.none { matcher ->
                            matcher.windowMatchesAnyOf(appWindow)
                        }
                    }

                if (visibleApps.size < matchers.size || visibleApps !is List) {
                    // Not enough windows in the visible list or visibleApps collection is not List
                    return@add false
                }

                for (i in matchers.indices) {
                    val matcher = matchers[i]
                    val window = visibleApps[i]

                    // Check if the window at this position matches the expected matcher
                    if (!matcher.windowMatchesAnyOf(window)) {
                        return@add false
                    }
                }

                return@add true
            }
        }

        /**
         * Wait for the activities to appear in proper stacks and for valid state in AM and WM.
         *
         * @param waitForActivityState array of activity states to wait for.
         */
        internal fun withValidState(vararg waitForActivityState: WaitForValidActivityState) =
            waitForValidStateCondition(*waitForActivityState)

        private fun waitForValidStateCondition(vararg waitForCondition: WaitForValidActivityState) =
            apply {
                add(ConditionsFactory.isWMStateComplete())
                if (waitForCondition.isNotEmpty()) {
                    add(
                        Condition(
                            "!shouldWaitForActivityState(${waitForCondition.joinToString()})"
                        ) {
                            !shouldWaitForActivities(it, *waitForCondition)
                        }
                    )
                }
            }

        fun withFullScreenAppCondition(componentMatcher: IWindowMatcher, displayId: Int) =
            waitForValidStateCondition(
                WaitForValidActivityState.Builder(componentMatcher)
                    .setWindowingMode(WindowConfiguration.WINDOWING_MODE_FULLSCREEN)
                    .setActivityType(WindowConfiguration.ACTIVITY_TYPE_STANDARD)
                    .setDisplayId(displayId)
                    .build()
            )

        fun withFreeformAppCondition(componentMatcher: IWindowMatcher, displayId: Int) =
            waitForValidStateCondition(
                WaitForValidActivityState.Builder(componentMatcher)
                    .setWindowingMode(WindowConfiguration.WINDOWING_MODE_FREEFORM)
                    .setActivityType(WindowConfiguration.ACTIVITY_TYPE_STANDARD)
                    .setDisplayId(displayId)
                    .build()
            )
    }

    companion object {
        // TODO(b/112837428): Implement a incremental retry policy to reduce the unnecessary
        // constant time, currently keep the default as 5*1s because most of the original code
        // uses it, and some tests might be sensitive to the waiting interval.
        private const val DEFAULT_RETRY_LIMIT = 20
        private const val DEFAULT_RETRY_INTERVAL_MS = 300L

        private val TOP_APPS_IGNORE_MATCHERS = listOf(POPUP_WINDOW)

        /** @return true if it should wait for some activities to become visible. */
        private fun shouldWaitForActivities(
            state: DeviceStateDump,
            vararg waitForActivitiesVisible: WaitForValidActivityState,
        ): Boolean {
            if (waitForActivitiesVisible.isEmpty()) {
                return false
            }
            return waitForActivitiesVisible
                .map { it.shouldWaitForActivity(state.wmState) }
                .reduce { accumulator, element -> accumulator or element }
        }

        /** @return true if we should wait for this activity to be in the correct state. */
        private fun WaitForValidActivityState.shouldWaitForActivity(
            wmState: WindowManagerState
        ): Boolean {
            val matcher = activityMatcher ?: error("Activity name missing in $this")
            val matchedWindowStates = wmState.getMatchingVisibleWindowState(matcher, displayId)

            if (matchedWindowStates.isEmpty()) {
                Log.i(LOG_TAG, "Activity window not visible: $windowIdentifier")
                return true
            }
            if (!wmState.isActivityVisible(matcher)) {
                Log.i(LOG_TAG, "Activity not visible: $matcher")
                return true
            }

            val shouldCheckStackId = stackId != INVALID_STACK_ID
            val shouldCheckActivityType = activityType != ACTIVITY_TYPE_UNDEFINED
            val details = buildString {
                fun Int.toModeName() = windowingModeToString(this)
                fun Int.toTypeName() = activityTypeToString(this)

                // Check if window is already the correct state requested by test.
                for ((index, ws) in matchedWindowStates.withIndex()) {
                    if (index != 0) append("\n")
                    append(" matched window #$index id=$windowIdentifier\n")

                    if (shouldCheckStackId && ws.stackId != stackId) {
                        append("  expected stackId=$stackId\n")
                        append("  actual stackId=${ws.stackId}")
                        continue
                    }
                    if (!ws.isWindowingModeCompatible(windowingMode)) {
                        append("  expected windowing mode=${windowingMode.toModeName()}\n")
                        append("  actual windowing mode=${ws.windowingMode.toModeName()}")
                        continue
                    }
                    if (shouldCheckActivityType && ws.activityType != activityType) {
                        append("  expected activity type=${activityType.toTypeName()}\n")
                        append("  actual activity type=${ws.activityType.toTypeName()}")
                        continue
                    }
                    // Found a window in correct state.
                    return false
                }
            }

            Log.i(LOG_TAG, "Window in incorrect state: $this\n$details")
            return true
        }
    }
}
