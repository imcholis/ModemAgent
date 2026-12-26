package com.modemagent.ui.manager

import android.app.Dialog
import android.graphics.Typeface
import android.os.Build
import android.text.InputType
import android.util.TypedValue
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.modemagent.R

/** Shared dialogs for manager screens (edit/choose/confirm/info) in the neutral dark theme. */
object ManagerDialogs {
    private fun dp(activity: AppCompatActivity, v: Int): Int =
        (v * activity.resources.displayMetrics.density).toInt()

    /**
     * Applies the dialog overlay: a stronger dim scrim for every API level, plus a blurred
     * backdrop on Android 12+ (API 31) using the platform cross-window blur. On older API
     * levels the scrim is made darker instead (safe fallback for minSdk 24). Also pins the
     * dialog width so content/buttons keep symmetric horizontal insets on all densities.
     */
    fun applyOverlay(dialog: Dialog) {
        val window = dialog.window ?: return
        val dm = dialog.context.resources.displayMetrics
        val width = (dm.widthPixels - (32 * dm.density).toInt()).coerceAtLeast((240 * dm.density).toInt())
        val lp = window.attributes
        lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_DIM_BEHIND
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            lp.dimAmount = 0.72f
            try {
                lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                lp.blurBehindRadius = (20 * dm.density).toInt()
                window.attributes = lp
                window.setBackgroundBlurRadius((20 * dm.density).toInt())
            } catch (_: Throwable) {
                window.attributes = lp
            }
        } else {
            // Pre-Android 12: no reliable window blur, so deepen the scrim instead.
            lp.dimAmount = 0.84f
            window.attributes = lp
        }
        try {
            window.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
        } catch (_: Throwable) {
            // Keep default window size if the platform refuses an explicit layout.
        }
    }

    fun styleButtons(dialog: AlertDialog, destructive: Boolean = false) {
        val ctx = dialog.context
        val positive: Button = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        val negative: Button? = dialog.getButton(AlertDialog.BUTTON_NEGATIVE)
        positive.isAllCaps = false
        positive.textSize = 14f
        positive.typeface = Typeface.DEFAULT_BOLD
        positive.setTextColor(ContextCompat.getColor(ctx, if (destructive) R.color.error else R.color.secondary))
        negative?.let {
            it.isAllCaps = false
            it.textSize = 14f
            it.setTextColor(ContextCompat.getColor(ctx, R.color.muted))
        }
    }

    fun edit(
        activity: AppCompatActivity,
        title: String,
        initial: String,
        hint: String = "",
        inputType: Int = InputType.TYPE_CLASS_TEXT,
        multiline: Boolean = false,
        validator: (String) -> String? = { null },
        onSave: (String) -> Unit
    ) {
        val pad = dp(activity, 24)
        val box = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setPadding(pad, dp(activity, 8), pad, 0)
        }
        val edit = EditText(activity).apply {
            setText(initial)
            this.hint = hint
            setTextColor(ContextCompat.getColor(activity, R.color.on_surface))
            setHintTextColor(ContextCompat.getColor(activity, R.color.muted))
            setBackgroundResource(R.drawable.bg_input)
            setPadding(dp(activity, 12), dp(activity, 12), dp(activity, 12), dp(activity, 12))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            minimumHeight = dp(activity, 48)
            this.inputType = if (multiline) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE else inputType
            isSingleLine = !multiline
            if (multiline) minLines = 3
        }
        box.addView(edit, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val error = TextView(activity).apply {
            setTextColor(ContextCompat.getColor(activity, R.color.error))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, dp(activity, 6), 0, 0)
            visibility = TextView.GONE
        }
        box.addView(error, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle(title)
            .setView(box)
            .setNegativeButton("Batal", null)
            .setPositiveButton("Simpan", null)
            .create()
        dialog.setOnShowListener {
            styleButtons(dialog)
            applyOverlay(dialog)
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val text = edit.text.toString().trim()
                val msg = validator(text)
                if (msg != null) {
                    error.text = msg
                    error.visibility = TextView.VISIBLE
                    edit.setBackgroundResource(R.drawable.bg_input_error)
                    return@setOnClickListener
                }
                edit.setBackgroundResource(R.drawable.bg_input)
                dialog.dismiss()
                onSave(text)
            }
        }
        dialog.show()
    }

    fun choose(
        activity: AppCompatActivity,
        title: String,
        options: List<String>,
        selected: Int = -1,
        onPick: (Int) -> Unit
    ) {
        val labels = options.mapIndexed { i, s -> if (i == selected) "$s  (aktif)" else s }.toTypedArray()
        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle(title)
            .setItems(labels) { _, which -> onPick(which) }
            .setNegativeButton("Batal", null)
            .create()
        dialog.setOnShowListener {
            styleButtons(dialog)
            applyOverlay(dialog)
        }
        dialog.show()
    }

    fun confirm(
        activity: AppCompatActivity,
        title: String,
        message: String,
        positive: String = "Lanjut",
        destructive: Boolean = false,
        onCancel: () -> Unit = {},
        onConfirm: () -> Unit
    ) {
        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle(title)
            .setMessage(message)
            .setNegativeButton("Batal") { _, _ -> onCancel() }
            .setPositiveButton(positive) { _, _ -> onConfirm() }
            .create()
        dialog.setOnCancelListener { onCancel() }
        dialog.setOnShowListener {
            styleButtons(dialog, destructive)
            applyOverlay(dialog)
        }
        dialog.show()
    }

    fun info(activity: AppCompatActivity, title: String, message: String) {
        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("Tutup", null)
            .create()
        dialog.setOnShowListener {
            styleButtons(dialog)
            applyOverlay(dialog)
        }
        dialog.show()
    }
}
