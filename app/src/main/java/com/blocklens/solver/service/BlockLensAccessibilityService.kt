package com.blocklens.solver.service

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.blocklens.solver.capture.GridGeometry
import com.blocklens.solver.capture.NodeTreeReader
import com.blocklens.solver.capture.PixelReader
import com.blocklens.solver.capture.ScreenCapture
import com.blocklens.solver.core.Board
import com.blocklens.solver.core.ComboState
import com.blocklens.solver.core.Pieces
import com.blocklens.solver.core.Shape
import com.blocklens.solver.core.Solution
import com.blocklens.solver.core.Solver
import com.blocklens.solver.overlay.OverlayController
import com.blocklens.solver.prefs.Settings

/**
 * The only component that reads the other app.
 *
 * It is a plain AccessibilityService: Android hands it window events, it walks the
 * node tree (and, if the user granted it, a mirrored screen frame), and it publishes
 * the resulting board to the overlay. It never sends input to the game, never reads
 * the game's storage, and never modifies the game's package.
 */
class BlockLensAccessibilityService : AccessibilityService() {

    private lateinit var settings: Settings
    private val main = Handler(Looper.getMainLooper())

    /** Last board we read, so the overlay can be redrawn without a new event. */
    @Volatile private var lastBoard: Board? = null
    @Volatile private var lastSolution: Solution? = null
    @Volatile private var lastReadAt = 0L

    private var pending = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        settings = Settings(this)
        instance = this
        OverlayController.attach(this, settings)
        if (settings.overlayEnabled) {
            OverlayController.show()
            scheduleRefresh(150)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (!settings.overlayEnabled) return

        val pkg = event.packageName?.toString().orEmpty()
        if (pkg == packageName) return // ignore our own overlay
        val target = settings.targetPackage
        if (target.isNotEmpty() && pkg != target) return

        scheduleRefresh(90)
    }

    override fun onInterrupt() {
        // Nothing to interrupt: we only observe.
    }

    override fun onDestroy() {
        instance = null
        OverlayController.detach()
        super.onDestroy()
    }

    /** Coalesces bursts of events into one read. */
    private fun scheduleRefresh(delayMs: Long) {
        if (pending) return
        pending = true
        main.postDelayed({
            pending = false
            refresh()
        }, delayMs)
    }

    /** Reads the board, solves it, and pushes the result to the overlay. */
    fun refresh() {
        if (!settings.overlayEnabled) return
        if (!settings.hasGrid) {
            OverlayController.showMessage("Align the grid first")
            return
        }
        val geo = GridGeometry(settings.gridLeft, settings.gridTop, settings.gridSize)

        val board = readBoard(geo)
        if (board == null) {
            OverlayController.showMessage("Can't see the board")
            return
        }

        val tray = settings.tray
        val shapes = ArrayList<Shape>(tray.size)
        val ids = ArrayList<String>(tray.size)
        for (id in tray) {
            val s = Pieces.shape(id) ?: continue
            shapes.add(s)
            ids.add(id)
        }

        val combo = settings.comboState()
        val solution = if (shapes.isEmpty()) {
            null
        } else {
            Solver.solve(board, shapes, ids, combo, beamWidth = 40)
        }

        lastBoard = board
        lastSolution = solution
        lastReadAt = System.currentTimeMillis()

        OverlayController.update(board, geo, solution, combo)
    }

    private fun readBoard(geo: GridGeometry): Board? {
        // 1) Exact path: the game exposes its cells as views.
        if (!settings.useScreenCapture) {
            val root: AccessibilityNodeInfo? = rootInActiveWindow
            val fromTree = NodeTreeReader.read(root, geo)
            if (fromTree != null) return fromTree
        }

        // 2) Pixel path: mirror the screen and sample the cells.
        if (ScreenCapture.isReady) {
            var bmp: Bitmap? = null
            try {
                bmp = ScreenCapture.grab()
                if (bmp != null) {
                    return PixelReader.read(bmp, geo, settings.fillThreshold).board
                }
            } catch (_: Throwable) {
            } finally {
                try { bmp?.recycle() } catch (_: Throwable) {}
            }
        }

        // 3) Last resort: the node tree even in capture mode.
        return NodeTreeReader.read(rootInActiveWindow, geo)
    }

    /** Called by the overlay's "re-solve" button. */
    fun reSolve() = refresh()

    /** Called when the user edits the board by hand in the overlay. */
    fun solveFor(board: Board) {
        val geo = GridGeometry(settings.gridLeft, settings.gridTop, settings.gridSize)
        val tray = settings.tray
        val shapes = tray.mapNotNull { Pieces.shape(it) }
        val ids = tray.filter { Pieces.shape(it) != null }
        val combo = settings.comboState()
        val solution = if (shapes.isEmpty()) null
        else Solver.solve(board, shapes, ids, combo, beamWidth = 40)
        lastBoard = board
        lastSolution = solution
        OverlayController.update(board, geo, solution, combo)
    }

    fun currentBoard(): Board? = lastBoard
    fun currentSolution(): Solution? = lastSolution
    fun currentCombo(): ComboState = settings.comboState()

    companion object {
        @Volatile var instance: BlockLensAccessibilityService? = null
            private set

        val isRunning: Boolean get() = instance != null
    }
}
