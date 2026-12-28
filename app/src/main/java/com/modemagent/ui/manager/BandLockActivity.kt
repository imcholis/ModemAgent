package com.modemagent.ui.manager
import com.modemagent.ui.Copy

import android.text.InputType
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.LinearLayout
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.modemagent.R
import com.modemagent.core.AgentState
import com.modemagent.core.BandAt
import com.modemagent.core.BandLock
import com.modemagent.core.BandPresets
import com.modemagent.core.ConfigStore
import com.modemagent.sys.BandBackendKind
import com.modemagent.sys.BandBackendSelector
import com.modemagent.sys.BandManager
import android.view.View
import com.google.android.material.button.MaterialButton

/** Manager Lock Band LTE (eksperimental) untuk modem MediaTek. */
class BandLockActivity : BaseManagerActivity() {
    private var snap = BandManager.BandSnapshot()
    private val chips = LinkedHashMap<Int, Chip>()
    private lateinit var chipGroup: ChipGroup
    private var ticks = 0
    private var btnApply: MaterialButton? = null
    private var btnReset: MaterialButton? = null
    private var bandCard: android.view.View? = null

    override fun title(): String = Copy.LOCK_BAND_LTE

    override fun subtitle(): String {
        val cfg = ConfigStore.get()
        if (snap.backend == BandBackendKind.NONE) return "Tidak didukung di perangkat ini"
        return if (cfg.bandLockEnabled) {
            val bands = BandLock.parseCsv(cfg.bandLockBands)
            if (bands.isEmpty()) "Aktif" else "Aktif · ${bands.size} band"
        } else "Tidak aktif"
    }

    override fun onRootKnown(root: Boolean) {
        reloadSnap(false)
    }

    override fun refreshLive() {
        ticks++
        if (ticks >= 10) {
            ticks = 0
            reloadSnap(true)
        }
    }

    override fun buildContent() {
        val c = ConfigStore.get()

        val status = card("Status Lock Band LTE")
        detailRow(status, "Band Aktif") {
            val st = AgentState
            if (st.lteBand.isNotBlank()) "Band ${st.lteBand} · ${netLabel(st.networkType)}" else "Belum terbaca (bukan 4G)"
        }
        detailRow(status, "Target Band") {
            if (snap.backend == BandBackendKind.NONE) "Tidak tersedia"
            else {
                val cfg = ConfigStore.get()
                val bands = BandLock.parseCsv(cfg.bandLockBands)
                if (bands.isEmpty()) "Semua band" else BandLock.label(bands)
            }
        }
        detailRow(status, "Status") {
            val cfg = ConfigStore.get()
            if (!cfg.bandLockEnabled) "Tidak aktif"
            else if (snap.backend == BandBackendKind.NONE) "Tidak didukung"
            else when (AgentState.bandLockState) {
                "applied" -> "Aktif"
                "manual" -> "Perlu diatur manual lewat menu MTK"
                "unsupported" -> "Tidak didukung di perangkat ini"
                "reverted" -> "Dilepas otomatis (fail-safe)"
                "error" -> "Gagal"
                "off" -> "Tidak aktif"
                else -> AgentState.bandLockState.ifBlank { "Tidak aktif" }
            }
        }
        detailRow(status, "Metode") {
            when (snap.backend) {
                BandBackendKind.AT_WRITE -> "Perintah AT otomatis"
                BandBackendKind.ENGINEER -> "Menu MTK manual"
                BandBackendKind.SETTINGS -> "Hanya mode jaringan"
                BandBackendKind.NONE -> "Tidak tersedia"
            }
        }
        infoRow(status, "Keterangan") {
            val cfg = ConfigStore.get()
            when {
                snap.backend == BandBackendKind.NONE ->
                    "Lock Band LTE tidak didukung di perangkat ini."
                !cfg.bandLockEnabled ->
                    "Lock Band LTE tidak aktif — modem memakai semua band yang didukung."
                else -> "Lock Band LTE aktif untuk ${BandLock.label(BandLock.parseCsv(cfg.bandLockBands))}. Fail-safe berjalan bila internet mati."
            }
        }
        if (AgentState.bandLockError.isNotBlank()) {
            infoRow(status, "Kendala") { AgentState.bandLockError }
        }
        if (techMode()) {
            infoRow(status, "Detail teknis", mono = true) {
                val writeOk = BandAt.isValidTemplate(ConfigStore.get().bandAtLockCmd) &&
                    BandAt.isValidTemplate(ConfigStore.get().bandAtResetCmd)
                BandBackendSelector.summary(snap.facts.copy(atWriteConfigured = writeOk), ConfigStore.get().bandLockBackend)
            }
        }

        val band = card(
            "Pilih Band LTE (Eksperimental)",
            "Batasi modem ke band 4G tertentu. Eksperimental — sinyal bisa hilang sementara dan lock dilepas otomatis bila internet mati."
        )
        bandCard = band.parent as? android.view.View
        chipGroup = ChipGroup(this).apply {
            isSingleSelection = false
            setPadding(0, dp(6), 0, dp(2))
        }
        for (b in COMMON_BANDS) ensureChip(b)
        band.addView(
            chipGroup,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
            }
        )
        row(band, "Band Kustom", "Ketik nomor band dipisahkan koma, mis. 1,3,8,40", { "" }) {
            editDialog(
                title = "Band Kustom",
                initial = selectedBands().joinToString(","),
                hint = "1,3,8,40",
                inputType = InputType.TYPE_CLASS_TEXT,
                validator = { v ->
                    if (BandLock.parseCsv(v).isEmpty()) "Tidak ada nomor band yang valid (1–71)" else null
                }
            ) { v ->
                val list = BandLock.parseCsv(v)
                for (b in list) ensureChip(b)
                syncChips(list)
                toast("Pilihan band diperbarui — tekan Terapkan Kunci")
            }
        }
        sectionLabel(band, "Preset Cepat")
        for (p in BandPresets.ALL) {
            row(band, p.label, p.description, { "" }) {
                syncChips(p.bands)
                toast("Preset ${p.label} dipilih — tekan Terapkan Kunci")
            }
        }
        switchSave(band, "Auto Reapply", "Terapkan ulang lock bila modem pindah band", c.bandLockReapply) { cfg, on ->
            cfg.copy(bandLockReapply = on)
        }
        row(band, "Metode Lock Band LTE", "Cara lock band diterapkan", {
            when (ConfigStore.get().bandLockBackend) {
                "engineer" -> "Menu MTK (manual)"
                "at" -> "Perintah AT"
                "settings" -> "Nonaktif (mode jaringan)"
                else -> "Otomatis"
            }
        }) {
            val opts = listOf(
                "Otomatis (deteksi perangkat)",
                "Menu MTK / EngineerMode (manual)",
                "Perintah AT (khusus teknisi)",
                "Nonaktif (hanya mode jaringan)"
            )
            val values = listOf("auto", "engineer", "at", "settings")
            val cur = values.indexOf(ConfigStore.get().bandLockBackend).coerceAtLeast(0)
            chooseDialog("Metode Lock Band LTE", opts, cur) { idx ->
                if (saveConfig { it.copy(bandLockBackend = values[idx]) }) reloadSnap(false)
            }
        }
        row(band, "Fail-safe", "Lepas kunci otomatis bila internet mati", {
            durationLabel(ConfigStore.get().bandLockFailSafeMs)
        }) {
            intDialog("Fail-safe (detik)", (ConfigStore.get().bandLockFailSafeMs / 1000).toInt(), 5..300) { n ->
                saveConfig { it.copy(bandLockFailSafeMs = n * 1000L) }
            }
        }
        val lockButtons = addButtonRow(
            band,
            listOf(
                Triple("Terapkan Kunci", true) { applySelected() },
                Triple("Reset ke Auto", false) { resetBands() }
            )
        )
        btnApply = lockButtons.getOrNull(0)
        btnReset = lockButtons.getOrNull(1)
        addButtonRow(
            band,
            listOf(
                Triple("Menu MTK", false) { openEngineer() },
                Triple("Periksa Ulang", false) { reloadSnap(false) }
            )
        )
        updateLockButtons()

        if (techMode()) {
            val adv = card(
                "Lanjutan Teknisi: Perintah AT",
                "Hanya untuk metode Perintah AT. Placeholder: {bands}, {mask}, {hexmask}. Isi kedua perintah agar metode AT aktif; kosongkan bila tidak yakin."
            )
            row(adv, "Perintah AT Kunci", "Contoh sesuai modem Anda", { ConfigStore.get().bandAtLockCmd.ifBlank { "Belum diatur" } }) {
                editDialog(
                    title = "Perintah AT Kunci",
                    initial = ConfigStore.get().bandAtLockCmd,
                    hint = "mis. AT+EBAND={bands}",
                    validator = { v -> if (!v.isBlank() && !BandAt.isValidTemplate(v)) "Maksimal 200 karakter tanpa karakter kontrol" else null }
                ) { v ->
                    if (saveConfig { it.copy(bandAtLockCmd = v) }) reloadSnap(false)
                }
            }
            row(adv, "Perintah AT Reset", "Untuk melepas Lock Band LTE", { ConfigStore.get().bandAtResetCmd.ifBlank { "Belum diatur" } }) {
                editDialog(
                    title = "Perintah AT Reset",
                    initial = ConfigStore.get().bandAtResetCmd,
                    hint = "mis. AT+EBAND=0xFFFF",
                    validator = { v -> if (!v.isBlank() && !BandAt.isValidTemplate(v)) "Maksimal 200 karakter tanpa karakter kontrol" else null }
                ) { v ->
                    if (saveConfig { it.copy(bandAtResetCmd = v) }) reloadSnap(false)
                }
            }
        } else {
            row(band, "Detail Teknis & Perintah AT", "Aktifkan Mode Teknis untuk opsi teknisi", { "Pengaturan" }, accentValue = true) {
                openSettings()
            }
        }
    }

    private fun ensureChip(band: Int): Chip {
        chips[band]?.let { return it }
        val chip = LayoutInflater.from(this).inflate(R.layout.view_band_chip, chipGroup, false) as Chip
        chip.text = "B$band"
        chip.isCheckable = true
        chip.isChecked = false
        chipGroup.addView(chip)
        chips[band] = chip
        return chip
    }

    private fun syncChips(bands: List<Int>) {
        val set = bands.toSet()
        for ((b, chip) in chips) chip.isChecked = b in set
    }

    private fun selectedBands(): List<Int> = chips.filterValues { it.isChecked }.keys.sorted()

    private fun updateLockButtons() {
        val supported = snap.backend != BandBackendKind.NONE
        btnApply?.isEnabled = supported
        btnReset?.isEnabled = supported
        bandCard?.visibility = if (supported) android.view.View.VISIBLE else android.view.View.GONE
    }

    private fun reloadSnap(silent: Boolean) {
        runTask(block = { BandManager.snapshot(this, rootOverride = rootAvailable) }, onDone = { s ->
            snap = s
            BandManager.publishState(s)
            updateLockButtons()
            toolbar.subtitle = subtitle()
            if (!silent) syncChips(BandLock.parseCsv(ConfigStore.get().bandLockBands))
        })
    }

    private fun applySelected() {
        val bands = selectedBands()
        if (bands.isEmpty()) {
            toast("Pilih minimal satu band")
            return
        }
        if (!requireRoot()) return
        confirmDialog(
            "Lock Band LTE?",
            "Modem dibatasi ke ${BandLock.label(bands)}. Sinyal bisa hilang bila band tidak tersedia; fail-safe melepas lock bila internet mati.",
            "Terapkan"
        ) {
            val cfg = ConfigStore.get()
            runTask(label = "Menerapkan Lock Band LTE…", block = {
                BandManager.applyBands(this, bands, cfg, reconnect = true)
            }, onDone = { res ->
                if (res.ok) {
                    saveConfigSilent {
                        it.copy(bandLockEnabled = true, bandLockBands = BandLock.csv(bands), bandLockReapply = true)
                    }
                    AgentState.bandLockState = "applied"
                    AgentState.bandLockBands = BandLock.csv(bands)
                    AgentState.bandLockError = ""
                    AgentState.bandLockAppliedAt = System.currentTimeMillis()
                    toast(res.message)
                } else {
                    toast(res.error)
                    if (res.error.contains("EngineerMode", ignoreCase = true)) {
                        infoDialog(
                            "Perlu menu MTK manual",
                            "Lock Band LTE otomatis tidak tersedia di ROM ini. Buka Menu MTK → Band Mode, atau isi perintah AT di Mode Teknis."
                        )
                    }
                }
                reloadSnap(true)
            })
        }
    }

    private fun resetBands() {
        if (!requireRoot()) return
        confirmDialog("Reset ke semua band?", "Lock Band LTE dilepas dan modem kembali memakai semua band yang didukung.", "Reset") {
            runTask(label = "Melepas Lock Band LTE…", block = {
                BandManager.resetBands(this, ConfigStore.get(), reconnect = true)
            }, onDone = { res ->
                if (res.ok) {
                    saveConfigSilent { it.copy(bandLockEnabled = false, bandLockBands = "") }
                    AgentState.bandLockState = "off"
                    AgentState.bandLockAppliedAt = 0L
                    AgentState.bandLockError = ""
                    syncChips(emptyList())
                    toast("Lock Band LTE dilepas ke semua band")
                } else {
                    toast(res.error)
                }
                reloadSnap(true)
            })
        }
    }

    private fun openEngineer() {
        runTask(block = { BandManager.openEngineerMode(this) }, onDone = { ok ->
            if (ok) toast("Menu MTK dibuka — pilih Band Mode")
            else infoDialog(
                "Menu MTK tidak tersedia",
                "Aplikasi EngineerMode MediaTek tidak ditemukan atau menu Band Mode tidak bisa dibuka di ROM ini."
            )
        })
    }

    companion object {
        private val COMMON_BANDS = listOf(1, 2, 3, 4, 5, 7, 8, 9, 12, 20, 28, 38, 40, 41)
    }
}
