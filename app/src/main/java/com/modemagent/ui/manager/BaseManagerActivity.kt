package com.modemagent.ui.manager

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.switchmaterial.SwitchMaterial
import com.modemagent.R
import com.modemagent.core.AgentState
import com.modemagent.core.Config
import com.modemagent.core.ConfigStore
import com.modemagent.sys.Shell
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Base for manager screens (Magisk/MacroDroid-inspired): MaterialToolbar with back,
 * scrollable card sections, tappable rows with live values, immediate auto-save
 * switches/rows with inline validation, and background root operations.
 */
abstract class BaseManagerActivity : AppCompatActivity() {
    protected lateinit var toolbar: MaterialToolbar
    protected lateinit var content: LinearLayout
    protected val io: ExecutorService = Executors.newSingleThreadExecutor()
    protected val main = Handler(Looper.getMainLooper())

    @Volatile
    protected var rootAvailable: Boolean? = null
    private val dynamicRows = ArrayList<Pair<TextView, () -> String>>()
    private var liveAttached = false
    private var rootChecking = false

    private val liveRunnable = object : Runnable {
        override fun run() {
            if (!liveAttached || isFinishing || isDestroyed) return
            val stateRoot = AgentState.rootAvailable
            if (stateRoot != null && stateRoot != rootAvailable) {
                rootAvailable = stateRoot
                onRootKnown(stateRoot)
            }
            refreshDynamicRows()
            toolbar.subtitle = subtitle()
            refreshLive()
            main.postDelayed(this, 1000L)
        }
    }

    protected abstract fun title(): String
    protected open fun subtitle(): String = ""
    protected abstract fun buildContent()
    protected open fun refreshLive() {}
    protected open fun onRootKnown(root: Boolean) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        rootAvailable = AgentState.rootAvailable
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(color(R.color.bg))
        }
        toolbar = MaterialToolbar(this).apply {
            setBackgroundColor(color(R.color.surface))
            setTitleTextColor(color(R.color.on_surface))
            setSubtitleTextColor(color(R.color.muted))
            setTitleTextAppearance(context, R.style.ToolbarTitle)
            setSubtitleTextAppearance(context, R.style.ToolbarSubtitle)
            setNavigationIcon(R.drawable.ic_arrow_back)
            navigationIcon?.setTint(color(R.color.on_surface))
            navigationContentDescription = "Kembali"
            setNavigationOnClickListener { finish() }
            title = this@BaseManagerActivity.title()
            subtitle = this@BaseManagerActivity.subtitle()
        }
        root.addView(toolbar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64)))
        root.addView(View(this).apply { setBackgroundColor(color(R.color.outline)) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }
        val sw = resources.configuration.screenWidthDp
        val side = if (sw > 600) ((sw - 560) / 2).coerceAtLeast(16) else 16
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(side), dp(16), dp(side), dp(32))
        }
        scroll.addView(
            content,
            android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        buildContent()
        refreshDynamicRows()
        val initial = rootAvailable
        if (initial != null) {
            onRootKnown(initial)
        }
    }

    override fun onResume() {
        super.onResume()
        liveAttached = true
        refreshRootState()
        main.removeCallbacks(liveRunnable)
        liveRunnable.run()
    }

    /** Re-checks root when the screen resumes (e.g. returning from the Magisk grant dialog). */
    private fun refreshRootState() {
        if (rootChecking) return
        rootChecking = true
        try {
            io.execute {
                val r = try {
                    Shell.isRoot()
                } catch (_: Throwable) {
                    false
                }
                AgentState.rootAvailable = r
                main.post {
                    rootChecking = false
                    if (isFinishing || isDestroyed) return@post
                    rootAvailable = r
                    onRootKnown(r)
                    refreshLive()
                }
            }
        } catch (_: Throwable) {
            rootChecking = false
        }
    }

    override fun onPause() {
        liveAttached = false
        main.removeCallbacks(liveRunnable)
        super.onPause()
    }

    override fun onDestroy() {
        liveAttached = false
        main.removeCallbacksAndMessages(null)
        io.shutdownNow()
        super.onDestroy()
    }

    // ---------------------------------------------------------------- helpers

    protected fun color(res: Int): Int = ContextCompat.getColor(this, res)

    protected fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    /** Human duration for millisecond settings (e.g. 3000 -> "3 detik", 1500 -> "1,5 detik"). */
    protected fun durationLabel(ms: Long): String = when {
        ms >= 60_000L && ms % 60_000L == 0L -> "${ms / 60_000L} menit"
        ms >= 1_000L && ms % 1_000L == 0L -> "${ms / 1_000L} detik"
        ms >= 1_000L -> String.format(java.util.Locale.US, "%.1f detik", ms / 1000.0).replace('.', ',')
        else -> "$ms ms"
    }

    protected fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    protected fun requireRoot(): Boolean {
        val r = rootAvailable
        if (r != true) {
            toast(if (r == false) "Butuh root untuk aksi ini" else "Memeriksa akses root… coba lagi sebentar")
            return false
        }
        return true
    }

    protected fun copyText(label: String, text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        toast("Disalin ke clipboard")
    }

    protected fun techMode(): Boolean = ConfigStore.get().techMode

    protected fun phaseLabel(phase: String): String = when (phase.uppercase()) {
        "IDLE" -> "Siap"
        "MONITOR" -> "Memantau"
        "MONITOR-NOROOT" -> "Memantau (tanpa root)"
        "QUIET" -> "Jam tenang"
        "THERMAL" -> "Suhu panas"
        "REFRESHING" -> "Memulihkan koneksi"
        "REBOOTING" -> "Sedang mulai ulang"
        "PAUSED" -> "Dijeda"
        "STOPPED" -> "Berhenti"
        else -> phase
    }

    protected fun netLabel(type: String): String = when (type.trim().uppercase()) {
        "LTE" -> "4G (LTE)"
        "LTE+" -> "4G+ (LTE)"
        "H+" -> "3G+ (H+)"
        "3G" -> "3G"
        "EDGE", "2G" -> "2G"
        "EVDO", "1X", "EHRPD" -> "3G (CDMA)"
        "IWLAN" -> "Panggilan lewat Wi-Fi"
        "?" -> "—"
        else -> type.ifBlank { "—" }
    }

    /** Opens Pengaturan tab; optionally scrolls to the Layanan & Kredensial card. */
    protected fun openSettings(credentials: Boolean = false) {
        try {
            val i = Intent(this, com.modemagent.ui.MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra("open_tab", "settings")
                if (credentials) putExtra("scroll_to", "credentials")
            }
            startActivity(i)
        } catch (t: Throwable) {
            toast("Gagal membuka Pengaturan: ${t.message}")
        }
    }

    private fun ripple(): android.graphics.drawable.Drawable? {
        val tv = TypedValue()
        if (theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)) {
            return ContextCompat.getDrawable(this, tv.resourceId)
        }
        return null
    }

    protected fun card(title: String, desc: String? = null): LinearLayout {
        val cardView = MaterialCardView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
            radius = dp(16).toFloat()
            cardElevation = 0f
            setCardBackgroundColor(color(R.color.surface))
            strokeColor = color(R.color.outline)
            strokeWidth = dp(1)
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
        }
        cardView.addView(box)
        box.addView(TextView(this).apply {
            text = title
            setTextColor(color(R.color.on_surface))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTypeface(typeface, Typeface.BOLD)
            setLineSpacing(0f, 1.15f)
        })
        if (!desc.isNullOrBlank()) {
            box.addView(TextView(this).apply {
                text = desc
                setTextColor(color(R.color.muted))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setLineSpacing(dp(2).toFloat(), 1.15f)
                setPadding(0, dp(6), 0, dp(2))
            })
        }
        content.addView(cardView)
        return box
    }

    /** Small uppercase group label inside a card (12sp muted). */
    protected fun sectionLabel(box: LinearLayout, text: String) {
        box.addView(TextView(this).apply {
            this.text = text.uppercase()
            setTextColor(color(R.color.muted))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(typeface, Typeface.BOLD)
            letterSpacing = 0.06f
            setPadding(0, dp(12), 0, dp(2))
        })
    }

    /**
     * Label + value pair (label muted 13sp left, value 14sp right). Keeps status values
     * scannable without a monospace dump; long values wrap under the label's right edge.
     */
    protected fun detailRow(
        box: LinearLayout,
        label: String,
        accentValue: Boolean = false,
        valueProvider: () -> String
    ): TextView {
        val holder = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(48)
            setPadding(0, dp(6), 0, dp(6))
        }
        holder.addView(TextView(this).apply {
            text = label
            setTextColor(color(R.color.muted))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val value = TextView(this).apply {
            setTextColor(color(if (accentValue) R.color.secondary else R.color.on_surface))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.END
            maxWidth = dp(190)
            setLineSpacing(dp(2).toFloat(), 1.15f)
            setPadding(dp(12), 0, 0, 0)
        }
        holder.addView(value, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        box.addView(holder, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        dynamicRows.add(value to valueProvider)
        return value
    }

    /** Label above a block of text (sans 14sp; set [mono] for commands/technical values). */
    protected fun infoRow(box: LinearLayout, label: String, mono: Boolean = false, provider: () -> String): TextView {
        box.addView(TextView(this).apply {
            text = label.uppercase()
            setTextColor(color(R.color.muted))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(typeface, Typeface.BOLD)
            letterSpacing = 0.06f
            setPadding(0, dp(12), 0, 0)
        })
        val value = TextView(this).apply {
            setTextColor(color(R.color.on_surface))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (mono) 13f else 14f)
            if (mono) typeface = Typeface.MONOSPACE
            setLineSpacing(dp(3).toFloat(), 1.2f)
            setPadding(0, dp(4), 0, dp(4))
        }
        box.addView(value, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        dynamicRows.add(value to provider)
        return value
    }

    /** Tappable row: title + subtitle left, value right + chevron. */
    protected fun row(
        box: LinearLayout,
        title: String,
        subtitle: String = "",
        valueProvider: () -> String = { "" },
        accentValue: Boolean = false,
        onClick: (() -> Unit)? = null
    ): TextView {
        val holder = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            minimumHeight = dp(56)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, dp(10))
            if (onClick != null) {
                isClickable = true
                isFocusable = true
                foreground = ripple()
                setOnClickListener { onClick() }
            }
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        top.addView(TextView(this).apply {
            text = title
            setTextColor(color(R.color.on_surface))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val value = TextView(this).apply {
            setTextColor(color(if (accentValue) R.color.secondary else R.color.muted))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.END
            maxWidth = dp(136)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(dp(8), 0, 0, 0)
        }
        top.addView(value, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        if (onClick != null) {
            top.addView(ImageView(this).apply {
                setImageResource(R.drawable.ic_chevron_right)
                setColorFilter(color(R.color.muted))
                setPadding(dp(4), 0, 0, 0)
            }, LinearLayout.LayoutParams(dp(20), dp(20)))
        }
        holder.addView(top, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        if (subtitle.isNotBlank()) {
            holder.addView(TextView(this).apply {
                text = subtitle
                setTextColor(color(R.color.muted))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setLineSpacing(dp(2).toFloat(), 1.15f)
                setPadding(0, dp(3), 0, 0)
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        box.addView(holder, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        dynamicRows.add(value to valueProvider)
        return value
    }

    protected fun switchRow(
        box: LinearLayout,
        title: String,
        subtitle: String = "",
        checked: Boolean,
        onChanged: (Boolean) -> Unit
    ): SwitchMaterial {
        val holder = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(56)
            setPadding(0, dp(8), 0, dp(8))
        }
        val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        left.addView(TextView(this).apply {
            text = title
            setTextColor(color(R.color.on_surface))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        })
        if (subtitle.isNotBlank()) {
            left.addView(TextView(this).apply {
                text = subtitle
                setTextColor(color(R.color.muted))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setLineSpacing(dp(2).toFloat(), 1.15f)
                setPadding(0, dp(3), 0, 0)
            })
        }
        holder.addView(left, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val sw = SwitchMaterial(this).apply {
            isChecked = checked
            minimumWidth = dp(48)
            minimumHeight = dp(48)
            val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
            thumbTintList = ColorStateList(states, intArrayOf(color(R.color.on_primary), color(R.color.muted)))
            trackTintList = ColorStateList(states, intArrayOf(color(R.color.primary), color(R.color.outline)))
            setOnCheckedChangeListener { _, isChecked -> onChanged(isChecked) }
        }
        holder.addView(sw, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        box.addView(holder, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return sw
    }

    /** Switch that immediately saves via [save]; reverts visually when config is invalid. */
    protected fun switchSave(
        box: LinearLayout,
        title: String,
        subtitle: String = "",
        current: Boolean,
        save: (Config, Boolean) -> Config
    ): SwitchMaterial {
        var suppress = false
        lateinit var sw: SwitchMaterial
        sw = switchRow(box, title, subtitle, current) { checked ->
            if (suppress) return@switchRow
            val ok = saveConfig { save(it, checked) }
            if (!ok) {
                suppress = true
                sw.isChecked = !checked
                suppress = false
            }
        }
        return sw
    }

    protected fun addButton(box: LinearLayout, text: String, primary: Boolean = false, onClick: () -> Unit): MaterialButton {
        val btn = MaterialButton(this).apply {
            this.text = text
            textSize = 14f
            cornerRadius = dp(12)
            isAllCaps = false
            minimumHeight = dp(48)
            minWidth = 0
            setPadding(dp(12), 0, dp(12), 0)
            gravity = Gravity.CENTER
            setTextColor(color(if (primary) R.color.on_primary else R.color.on_surface))
            backgroundTintList = ColorStateList.valueOf(color(if (primary) R.color.primary_dark else R.color.surface_variant))
            if (!primary) {
                strokeColor = ColorStateList.valueOf(color(R.color.outline))
                strokeWidth = dp(1)
            }
            setOnClickListener { onClick() }
        }
        box.addView(btn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(8)
        })
        return btn
    }

    protected fun addButtonRow(box: LinearLayout, specs: List<Triple<String, Boolean, () -> Unit>>): List<MaterialButton> {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val buttons = ArrayList<MaterialButton>()
        specs.forEachIndexed { i, (label, primary, action) ->
            val btn = MaterialButton(this).apply {
                text = label
                textSize = 13f
                cornerRadius = dp(12)
                isAllCaps = false
                minimumHeight = dp(48)
                minWidth = 0
                setPadding(dp(6), 0, dp(6), 0)
                gravity = Gravity.CENTER
                val enabledStates = arrayOf(intArrayOf(android.R.attr.state_enabled), intArrayOf())
                setTextColor(
                    ColorStateList(
                        enabledStates,
                        intArrayOf(color(if (primary) R.color.on_primary else R.color.on_surface), color(R.color.muted))
                    )
                )
                backgroundTintList = ColorStateList(
                    enabledStates,
                    intArrayOf(color(if (primary) R.color.primary_dark else R.color.surface_variant), color(R.color.surface))
                )
                if (!primary) {
                    strokeColor = ColorStateList.valueOf(color(R.color.outline))
                    strokeWidth = dp(1)
                }
                setOnClickListener { action() }
            }
            val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (i > 0) marginStart = dp(8)
                topMargin = dp(8)
            }
            row.addView(btn, lp)
            buttons.add(btn)
        }
        box.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return buttons
    }

    /** Helper for a small rounded icon block inside cards. */
    protected fun iconBlock(iconRes: Int): ImageView {
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color(R.color.surface_variant))
            setStroke(dp(1), color(R.color.outline))
        }
        return ImageView(this).apply {
            setImageResource(iconRes)
            setColorFilter(color(R.color.secondary))
            background = bg
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
    }

    // ---------------------------------------------------------------- dialogs

    protected fun editDialog(
        title: String,
        initial: String,
        hint: String = "",
        inputType: Int = android.text.InputType.TYPE_CLASS_TEXT,
        multiline: Boolean = false,
        validator: (String) -> String? = { null },
        onSave: (String) -> Unit
    ) = ManagerDialogs.edit(this, title, initial, hint, inputType, multiline, validator, onSave)

    protected fun chooseDialog(title: String, options: List<String>, selected: Int = -1, onPick: (Int) -> Unit) =
        ManagerDialogs.choose(this, title, options, selected, onPick)

    protected fun intDialog(title: String, initial: Int, range: IntRange, onSave: (Int) -> Unit) {
        val flags = android.text.InputType.TYPE_CLASS_NUMBER or
            (if (range.first < 0) android.text.InputType.TYPE_NUMBER_FLAG_SIGNED else 0)
        editDialog(
            title = title,
            initial = initial.toString(),
            hint = "${range.first}–${range.last}",
            inputType = flags,
            validator = { v ->
                val n = v.toIntOrNull()
                if (n == null || n !in range) "Harus ${range.first}–${range.last}" else null
            }
        ) { v -> onSave(v.toInt()) }
    }

    protected fun confirmDialog(
        title: String,
        message: String,
        positive: String = "Lanjut",
        destructive: Boolean = false,
        onCancel: () -> Unit = {},
        onConfirm: () -> Unit
    ) = ManagerDialogs.confirm(this, title, message, positive, destructive, onCancel, onConfirm)

    protected fun infoDialog(title: String, message: String) = ManagerDialogs.info(this, title, message)

    // ----------------------------------------------------------------- config

    protected fun saveConfig(update: (Config) -> Config): Boolean {
        val ok = saveConfigSilent(update)
        if (ok) toast("Tersimpan")
        return ok
    }

    protected fun saveConfigSilent(update: (Config) -> Config): Boolean {
        val current = ConfigStore.get()
        val next = update(current).sanitized()
        val errors = next.validate()
        if (errors.isNotEmpty()) {
            toast(errors.first())
            return false
        }
        ConfigStore.update(next)
        refreshDynamicRows()
        return true
    }

    // ------------------------------------------------------------- background

    protected fun <T> runTask(label: String? = null, block: () -> T, onDone: (T) -> Unit) {
        if (!label.isNullOrBlank()) toast(label)
        try {
            io.execute {
                var value: T? = null
                var error: String? = null
                try {
                    value = block()
                } catch (t: Throwable) {
                    error = t.message ?: t.javaClass.simpleName
                }
                main.post {
                    if (isFinishing || isDestroyed) return@post
                    refreshDynamicRows()
                    if (error != null) {
                        toast("Gagal: $error")
                    } else {
                        @Suppress("UNCHECKED_CAST")
                        onDone(value as T)
                    }
                }
            }
        } catch (t: Throwable) {
            toast("Gagal: ${t.message}")
        }
    }

    private fun refreshDynamicRows() {
        for ((view, provider) in dynamicRows) {
            try {
                view.text = provider()
            } catch (_: Throwable) {
            }
        }
    }
}
