package com.shabydevelop.eattrack

enum class EventType(val label: String) {
    UNHEALTHY("אכילה לא בריאה"), HEALTHY("אכילה בריאה"), AVOIDED("ויתור על פיתוי"), AEROBIC("פעילות אירובית"), WATER("שתיית מים")
}

internal fun FoodKind?.healthLabel(healthy: Boolean): String =
    if (this == FoodKind.SNACK) {
        if (healthy) "בריא" else "לא בריא"
    } else {
        if (healthy) "בריאה" else "לא בריאה"
    }

val EventType.supportsReasons: Boolean
    get() = this == EventType.UNHEALTHY || this == EventType.AVOIDED
