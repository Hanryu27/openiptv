package io.github.hanryu27.openiptv.feature.tv.components

/** Una acción de un [TvDialog]; la primera recibe el foco al abrirse. */
data class DialogAction(
    val label: String,
    val onClick: () -> Unit,
)
