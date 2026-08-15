package app.gaslk.feature.home

enum class MeterVisualKind {
    VIZAR,
    GENERIC,
}

/**
 * Maps a backend meter model/name to a local visual. The mapping is intentionally local:
 * no third-party image request is made from the subscriber dashboard.
 */
object MeterVisualCatalog {
    fun resolve(modelName: String?): MeterVisualKind {
        val normalized = modelName.orEmpty().trim().uppercase()
        return when {
            normalized.contains("VIZAR") || normalized.contains("ВИЗАР") -> MeterVisualKind.VIZAR
            else -> MeterVisualKind.GENERIC
        }
    }
}
