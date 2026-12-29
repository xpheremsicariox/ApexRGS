package com.pheremsicario.apexrgs.app.mobile.feature.home

import com.pheremsicario.apexrgs.R

internal enum class HomeSection(val label: Int) {
    SYSTEMS(R.string.title_systems),
    RECENT(R.string.recent),
    FAVORITES(R.string.favorites),
    DISCOVER(R.string.discover),
}

internal data class HomeLayout(
    val order: List<HomeSection> = HomeSection.values().toList(),
    val hidden: Set<HomeSection> = emptySet(),
    val compact: Boolean = false,
    val showHeader: Boolean = true,
    val showFeatured: Boolean = true,
) {
    fun move(
        section: HomeSection,
        delta: Int,
    ): HomeLayout {
        val index = order.indexOf(section)
        if (index + delta !in order.indices) return this
        val updated = order.toMutableList()
        updated.add(index + delta, updated.removeAt(index))
        return copy(order = updated)
    }

    fun toggle(section: HomeSection) = copy(hidden = if (section in hidden) hidden - section else hidden + section)

    fun encode() =
        listOf(order.joinToString(), hidden.joinToString(), compact, showHeader, showFeatured).joinToString("|")

    companion object {
        fun decode(value: String): HomeLayout {
            val parts = value.split('|')
            val all = HomeSection.values().toList()

            fun sections(index: Int) =
                parts.getOrNull(index).orEmpty().split(", ").mapNotNull { key -> all.find { it.name == key } }

            return HomeLayout(
                order = (sections(0) + all).distinct(),
                hidden = sections(1).toSet(),
                compact = parts.getOrNull(2) == "true",
                showHeader = parts.getOrNull(3) != "false",
                showFeatured = parts.getOrNull(4) != "false",
            )
        }
    }
}
