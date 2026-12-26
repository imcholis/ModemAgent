package com.modemagent.ui

import android.text.InputType
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.modemagent.R
import com.modemagent.core.ConfigStore
import com.modemagent.core.PasswordAuth
import com.modemagent.ui.manager.ManagerDialogs

/** Shared Android dialogs for changing/resetting the HTTP API password. */
object PasswordDialogs {
    private fun dp(activity: AppCompatActivity, v: Int): Int =
        (v * activity.resources.displayMetrics.density).toInt()

    private fun passwordField(activity: AppCompatActivity, hint: String): EditText =
        EditText(activity).apply {
            this.hint = hint
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            isSingleLine = true
            setTextColor(ContextCompat.getColor(activity, R.color.on_surface))
            setHintTextColor(ContextCompat.getColor(activity, R.color.muted))
            setBackgroundResource(R.drawable.bg_input)
            setPadding(dp(activity, 12), dp(activity, 12), dp(activity, 12), dp(activity, 12))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            minimumHeight = dp(activity, 48)
        }

    /** Dialog ubah password: wajib password lama + password baru + konfirmasi. */
    fun change(activity: AppCompatActivity, onDone: (Boolean) -> Unit = {}) {
        val pad = dp(activity, 24)
        val box = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setPadding(pad, dp(activity, 8), pad, 0)
        }
        fun addField(field: EditText, topDp: Int) {
            box.addView(
                field,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(activity, topDp) }
            )
        }
        val oldField = passwordField(activity, "Password lama")
        val newField = passwordField(activity, "Password baru (min 6 karakter)")
        val confirmField = passwordField(activity, "Konfirmasi password baru")
        addField(oldField, 0)
        addField(newField, 10)
        addField(confirmField, 10)
        val error = TextView(activity).apply {
            setTextColor(ContextCompat.getColor(activity, R.color.error))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, dp(activity, 6), 0, 0)
            visibility = View.GONE
        }
        box.addView(
            error,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle("Ubah Password API")
            .setView(box)
            .setNegativeButton("Batal", null)
            .setPositiveButton("Simpan", null)
            .create()
        dialog.setOnShowListener {
            ManagerDialogs.styleButtons(dialog)
            ManagerDialogs.applyOverlay(dialog)
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val oldPw = oldField.text.toString()
                val newPw = newField.text.toString()
                val confirmPw = confirmField.text.toString()
                fun fail(msg: String) {
                    error.text = msg
                    error.visibility = View.VISIBLE
                }
                val cfg = ConfigStore.get()
                if (!PasswordAuth.verifyHash(cfg.httpApiPasswordHash, oldPw)) {
                    fail("Password lama salah")
                    return@setOnClickListener
                }
                val invalid = PasswordAuth.validateNewPassword(newPw)
                if (invalid != null) {
                    fail(invalid)
                    return@setOnClickListener
                }
                if (newPw != confirmPw) {
                    fail("Konfirmasi password tidak sama")
                    return@setOnClickListener
                }
                if (newPw == oldPw) {
                    fail("Password baru tidak boleh sama dengan password lama")
                    return@setOnClickListener
                }
                try {
                    ConfigStore.update(cfg.copy(httpApiPasswordHash = PasswordAuth.createHash(newPw)))
                } catch (t: Throwable) {
                    fail("Gagal menyimpan: ${t.message}")
                    return@setOnClickListener
                }
                dialog.dismiss()
                onDone(true)
            }
        }
        dialog.show()
    }

    /** Reset khusus Android: langsung kembali ke password default 123456 tanpa password lama. */
    fun reset(activity: AppCompatActivity, onDone: (Boolean) -> Unit = {}) {
        ManagerDialogs.confirm(
            activity,
            "Reset Password API?",
            "Password API dikembalikan ke default 123456. Dashboard dan otomasi harus memakai password default lagi.",
            "Reset",
            destructive = true
        ) {
            val ok = try {
                ConfigStore.update(
                    ConfigStore.get().copy(
                        httpApiPasswordHash = PasswordAuth.createHash(PasswordAuth.DEFAULT_PASSWORD)
                    )
                )
                true
            } catch (_: Throwable) {
                false
            }
            onDone(ok)
        }
    }
}
