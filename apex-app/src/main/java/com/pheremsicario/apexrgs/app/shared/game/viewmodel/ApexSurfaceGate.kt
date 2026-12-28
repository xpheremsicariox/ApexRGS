package com.pheremsicario.apexrgs.app.shared.game.viewmodel

/**
 * Serializes native viewport/reset work against the Android surface
 * lifecycle. Pure logic, unit tested.
 *
 * Why: the viewport setter crosses into the native view and can sync
 * with the GL/emulation thread. Applying it before the surface exists,
 * after it is destroyed, or for a stale surface generation (rotate
 * recreates the surface) races the renderer present path. Every surface
 * creation starts a new generation; viewport work is only applied to
 * the live generation with sane dimensions, deferred while no surface
 * is alive, and dropped when its generation has been superseded.
 */
internal class ApexSurfaceGate {
    data class Rect(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
    )

    sealed interface Decision {
        /** Surface alive at [generation]; apply now, rechecking it. */
        data class Apply(
            val generation: Int,
        ) : Decision

        /** No live surface yet; keep as pending for the next change. */
        data object Defer : Decision

        /** Request belonged to a dead generation; drop it. */
        data object DropStale : Decision
    }

    private var generation = 0
    private var alive = false
    private var width = 0
    private var height = 0

    @Synchronized
    fun surfaceCreated(): Int {
        generation += 1
        alive = false
        width = 0
        height = 0
        return generation
    }

    /** Returns the live generation, or null for insane dimensions. */
    @Synchronized
    fun surfaceChanged(
        newWidth: Int,
        newHeight: Int,
    ): Int? {
        if (generation == 0) generation = 1
        if (newWidth < MIN_SURFACE_EDGE || newHeight < MIN_SURFACE_EDGE) {
            alive = false
            return null
        }
        width = newWidth
        height = newHeight
        alive = true
        return generation
    }

    @Synchronized
    fun surfaceDestroyed(): Int {
        alive = false
        width = 0
        height = 0
        return generation
    }

    @Synchronized
    fun currentGeneration(): Int = generation

    /** Live surface size in px, or null while no surface is alive. */
    @Synchronized
    fun surfaceSize(): Pair<Int, Int>? = if (alive) width to height else null

    @Synchronized
    fun isAlive(generation: Int): Boolean = alive && generation == this.generation

    /**
     * Decide a viewport request captured at [requestedGeneration]
     * (0 = caller did not capture one, treat as current intent).
     */
    @Synchronized
    fun decide(requestedGeneration: Int): Decision =
        when {
            requestedGeneration in 1 until generation -> Decision.DropStale
            alive -> Decision.Apply(generation)
            else -> Decision.Defer
        }

    companion object {
        const val MIN_SURFACE_EDGE = 2

        // A real game viewport is never a sliver: portrait game area is
        // ~0.48 of height, compact landscape ~0.6 of width, and even
        // 50% game-size scaling stays above 0.2. Anything under 0.05
        // is a mid-layout transition rect; handing the renderer a
        // few-pixel viewport during boot is needless native risk.
        private const val MIN_SPAN = 0.05f

        /**
         * Clamp a normalized viewport rect into the unit square.
         * Returns null for non-finite or degenerate rects so layout
         * races (zero-size container mid-rotate) never reach native.
         */
        fun sanitize(rect: Rect): Rect? {
            val values = listOf(rect.left, rect.top, rect.right, rect.bottom)
            if (values.any { !it.isFinite() }) return null
            val left = rect.left.coerceIn(0f, 1f)
            val top = rect.top.coerceIn(0f, 1f)
            val right = rect.right.coerceIn(0f, 1f)
            val bottom = rect.bottom.coerceIn(0f, 1f)
            if (right - left < MIN_SPAN || bottom - top < MIN_SPAN) return null
            return Rect(left, top, right, bottom)
        }

        /** EGL/GS surfaces prefer even edges; 431x960 becomes 430x960. */
        fun evenEdge(value: Int): Int = (value - value % 2).coerceAtLeast(MIN_SURFACE_EDGE)
    }
}
