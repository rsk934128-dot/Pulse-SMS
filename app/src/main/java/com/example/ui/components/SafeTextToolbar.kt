package com.example.ui.components

import android.graphics.Rect as AndroidRect
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewTreeObserver
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import java.util.Collections
import java.util.WeakHashMap
import kotlin.math.roundToInt

private const val MENU_ID_COPY = 0
private const val MENU_ID_PASTE = 1
private const val MENU_ID_CUT = 2
private const val MENU_ID_SELECT_ALL = 3

/**
 * Lifecycle-safe replacement for Compose 1.7's AndroidTextToolbar.
 * Ensures ActionMode.finish() is never called twice on the same TYPE_FLOATING instance
 * and cleanly tracks DecorView destruction so DecorView never logs
 * "Destroying unexpected ActionMode instance of TYPE_FLOATING".
 */
class SafeTextToolbar(
    private val view: View
) : TextToolbar {

    private var activeActionMode: ActionMode? = null
    private val finishedModes: MutableSet<ActionMode> =
        Collections.newSetFromMap(WeakHashMap())

    private var currentRect: Rect = Rect.Zero
    private var onCopyRequested: (() -> Unit)? = null
    private var onPasteRequested: (() -> Unit)? = null
    private var onCutRequested: (() -> Unit)? = null
    private var onSelectAllRequested: (() -> Unit)? = null

    override var status: TextToolbarStatus = TextToolbarStatus.Hidden
        private set

    private val callback = object : ActionMode.Callback2() {
        override fun onCreateActionMode(mode: ActionMode?, menu: Menu?): Boolean {
            if (mode == null || menu == null) return false
            populateMenu(menu)
            return menu.size() > 0
        }

        override fun onPrepareActionMode(mode: ActionMode?, menu: Menu?): Boolean {
            if (mode == null || menu == null) return false
            menu.clear()
            populateMenu(menu)
            return true
        }

        override fun onActionItemClicked(mode: ActionMode?, item: MenuItem?): Boolean {
            val action = when (item?.itemId) {
                MENU_ID_COPY -> onCopyRequested
                MENU_ID_PASTE -> onPasteRequested
                MENU_ID_CUT -> onCutRequested
                MENU_ID_SELECT_ALL -> onSelectAllRequested
                else -> null
            } ?: return false

            action.invoke()
            finishSafely(mode)
            return true
        }

        override fun onDestroyActionMode(mode: ActionMode?) {
            if (mode != null) {
                finishedModes.add(mode)
            }
            if (mode == null || mode === activeActionMode) {
                activeActionMode = null
                status = TextToolbarStatus.Hidden
            }
        }

        override fun onGetContentRect(mode: ActionMode?, view: View?, outRect: AndroidRect?) {
            outRect?.set(
                currentRect.left.roundToInt(),
                currentRect.top.roundToInt(),
                currentRect.right.roundToInt(),
                currentRect.bottom.roundToInt()
            )
        }
    }

    private fun populateMenu(menu: Menu) {
        onCopyRequested?.let {
            menu.add(Menu.NONE, MENU_ID_COPY, MENU_ID_COPY, android.R.string.copy)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
        }
        onPasteRequested?.let {
            menu.add(Menu.NONE, MENU_ID_PASTE, MENU_ID_PASTE, android.R.string.paste)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
        }
        onCutRequested?.let {
            menu.add(Menu.NONE, MENU_ID_CUT, MENU_ID_CUT, android.R.string.cut)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
        }
        onSelectAllRequested?.let {
            menu.add(Menu.NONE, MENU_ID_SELECT_ALL, MENU_ID_SELECT_ALL, android.R.string.selectAll)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
        }
    }

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?
    ) {
        this.currentRect = rect
        this.onCopyRequested = onCopyRequested
        this.onPasteRequested = onPasteRequested
        this.onCutRequested = onCutRequested
        this.onSelectAllRequested = onSelectAllRequested

        val hasAnyAction = onCopyRequested != null ||
            onPasteRequested != null ||
            onCutRequested != null ||
            onSelectAllRequested != null

        if (!hasAnyAction || !view.isAttachedToWindow || view.windowToken == null) {
            hide()
            return
        }

        val existing = activeActionMode
        if (existing == null) {
            val started = try {
                view.startActionMode(callback, ActionMode.TYPE_FLOATING)
            } catch (_: Throwable) {
                null
            }
            activeActionMode = started
            status = if (started != null) TextToolbarStatus.Shown else TextToolbarStatus.Hidden
        } else {
            status = TextToolbarStatus.Shown
            try {
                existing.invalidateContentRect()
                existing.invalidate()
            } catch (_: Throwable) {
                finishSafely(existing)
            }
        }
    }

    override fun hide() {
        finishSafely(activeActionMode)
    }

    fun onHostDetached() {
        activeActionMode?.let { finishedModes.add(it) }
        activeActionMode = null
        status = TextToolbarStatus.Hidden
    }

    private fun finishSafely(targetMode: ActionMode?) {
        status = TextToolbarStatus.Hidden
        val mode = targetMode ?: return
        if (activeActionMode === mode) {
            activeActionMode = null
        }
        if (finishedModes.add(mode)) {
            if (view.isAttachedToWindow) {
                try {
                    mode.finish()
                } catch (_: Throwable) {
                    // Ignore framework teardown races
                }
            }
        }
    }
}

@Composable
fun ProvideSafeTextToolbar(
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    val safeToolbar = remember(view) { SafeTextToolbar(view) }

    DisposableEffect(view, safeToolbar) {
        val attachListener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit
            override fun onViewDetachedFromWindow(v: View) {
                safeToolbar.onHostDetached()
            }
        }
        val focusListener = ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
            if (!hasFocus) {
                safeToolbar.hide()
            }
        }
        view.addOnAttachStateChangeListener(attachListener)
        val observer = view.viewTreeObserver
        if (observer.isAlive) {
            observer.addOnWindowFocusChangeListener(focusListener)
        }
        onDispose {
            view.removeOnAttachStateChangeListener(attachListener)
            val currentObserver = view.viewTreeObserver
            if (currentObserver.isAlive) {
                currentObserver.removeOnWindowFocusChangeListener(focusListener)
            }
            if (view.isAttachedToWindow) {
                safeToolbar.hide()
            } else {
                safeToolbar.onHostDetached()
            }
        }
    }

    CompositionLocalProvider(LocalTextToolbar provides safeToolbar) {
        content()
    }
}
