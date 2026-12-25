package com.pheremsicario.apexrgs.app.shared.gamecrash

/**
 * Tiny in-memory ring of the last user/lifecycle actions before a
 * freeze (menu open, tab, rotate, pause...). Pure logic so it is unit
 * tested; persistence lives in [GameExitDiagnostics] and is async, so
 * recording an action never does IO on the caller's (main) thread.
 * Actions are fixed labels only — never game names, paths or input
 * content.
 */
internal class ApexBreadcrumbRing(
    private val capacity: Int = DEFAULT_CAPACITY,
) {
    private val entries = ArrayDeque<String>()

    @Synchronized
    fun add(
        elapsedMs: Long,
        action: String,
    ): List<String> {
        val clean = action.replace("\n", " ").take(MAX_ACTION_CHARS)
        entries.addLast("+$elapsedMs ms $clean")
        while (entries.size > capacity) entries.removeFirst()
        return entries.toList()
    }

    @Synchronized
    fun clear() {
        entries.clear()
    }

    @Synchronized
    fun snapshot(): List<String> = entries.toList()

    companion object {
        const val DEFAULT_CAPACITY = 8
        const val MAX_ACTION_CHARS = 80

        /** File body: first line write timestamp, then one action per line. */
        fun format(
            timestampMs: Long,
            actions: List<String>,
        ): String = (listOf(timestampMs.toString()) + actions).joinToString("\n")

        /** Actions from a [format] body written at/after [sinceMs]. */
        fun parse(
            body: String?,
            sinceMs: Long,
        ): List<String> {
            val lines = body?.lines().orEmpty()
            val writtenAt = lines.firstOrNull()?.toLongOrNull() ?: return emptyList()
            if (sinceMs > 0 && writtenAt < sinceMs) return emptyList()
            return lines.drop(1).filter { it.isNotBlank() }.takeLast(DEFAULT_CAPACITY)
        }
    }
}
