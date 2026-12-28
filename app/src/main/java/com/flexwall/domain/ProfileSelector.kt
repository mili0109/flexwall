package com.flexwall.domain

import com.flexwall.domain.model.ProfileId
import com.flexwall.domain.model.ScreenProfile
import kotlin.math.max
import kotlin.math.min

/**
 * Decide qué perfil corresponde a una superficie según su proporción real, sin modelos ni displayId.
 * Las pantallas interiores plegables (y tabletas) son casi cuadradas; las exteriores y los teléfonos, alargadas.
 */
object ProfileSelector {
    const val MAIN_MAX_RATIO = 1.65f

    fun roleFor(width: Int, height: Int): ProfileId {
        if (width <= 0 || height <= 0) return ProfileId.COVER
        val ratio = max(width, height).toFloat() / min(width, height)
        return if (ratio < MAIN_MAX_RATIO) ProfileId.MAIN else ProfileId.COVER
    }

    /** Si el perfil que toca está vacío se usa el otro, para no dejar la pantalla en negro. */
    fun effectiveProfile(role: ProfileId, profiles: Map<ProfileId, ScreenProfile>): ScreenProfile? =
        profiles[role]?.takeIf { it.wallpaperId != null }
            ?: profiles.values.firstOrNull { it.wallpaperId != null }
}
