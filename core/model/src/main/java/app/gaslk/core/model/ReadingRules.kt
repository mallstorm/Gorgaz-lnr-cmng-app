package app.gaslk.core.model

enum class ReadingValidationError {
    EMPTY,
    NEGATIVE,
    LOWER_THAN_PREVIOUS,
    IMPLAUSIBLY_LARGE,
}

object ReadingRules {
    fun validate(previous: Double?, newValue: Double?): ReadingValidationError? = when {
        newValue == null -> ReadingValidationError.EMPTY
        newValue < 0.0 -> ReadingValidationError.NEGATIVE
        previous != null && newValue < previous -> ReadingValidationError.LOWER_THAN_PREVIOUS
        newValue > 999_999_999.0 -> ReadingValidationError.IMPLAUSIBLY_LARGE
        else -> null
    }
}
