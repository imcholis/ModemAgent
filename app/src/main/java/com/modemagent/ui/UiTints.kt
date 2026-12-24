package com.modemagent.ui

import android.content.Context
import android.content.res.ColorStateList
import androidx.core.content.ContextCompat
import com.google.android.material.switchmaterial.SwitchMaterial
import com.modemagent.R

/** Consistent stateful switch colors (visible off-state thumb/track + blue active state). */
object UiTints {
    fun applySwitch(sw: SwitchMaterial, context: Context) {
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        sw.thumbTintList = ColorStateList(
            states,
            intArrayOf(ContextCompat.getColor(context, R.color.on_primary), ContextCompat.getColor(context, R.color.muted))
        )
        sw.trackTintList = ColorStateList(
            states,
            intArrayOf(ContextCompat.getColor(context, R.color.primary), ContextCompat.getColor(context, R.color.outline))
        )
    }
}
