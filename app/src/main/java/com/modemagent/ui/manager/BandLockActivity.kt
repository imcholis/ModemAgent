package com.modemagent.ui.manager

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

/** Manager kunci band LTE (eksperimental) untuk modem MediaTek. */
class BandLockActivity : BaseManagerActivity() {
    private var snap = BandManager.BandSnapshot()
    private val chips = LinkedHashMap<Int, Chip>()
    private lateinit var chipGroup: ChipGroup
    private var ticks = 0
    private var btnApply: MaterialButton? = null
    private var btnReset: MaterialButton? = null
    private var bandCard: android.view.View? = null

    override fun title(): String = "Kunci Band LTE"

    override fun subtitle(): String {
        val cfg = ConfigStore.get()
        if (snap.backend == BandBackendKind.NONE) return "Tidak didukung di perangkat ini"
        return if (cfg.bandLockEnabled) {
            val bands = BandLock.parseCsv(cfg.bandLockBands)
            if (bands.isEmpty()) "Kunci aktif" else "Kunci aktif · ${bands.size} band"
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

        val status = card("Status Kunci Band")
        detailRow(status, "Band Aktif") {
            val st = AgentState
            if (st.lteBand.isNotBlank()) "Band ${st.lteBand} · ${netLabel(st.networkType)}" else "Belum terbaca (bukan 4G)"
        }
        detailRow(status, "Target Kunci") {
            if (snap.backend == BandBackendKind.NONE) "Tidak tersedia"
            else {
                val cfg = ConfigStore.get()
                val bands = BandLock.parseCsv(cfg.bandLockBands)
                if (bands.isEmpty()) "Semua band" else BandLock.label(bands)
            }
        }
        detailRow(status, "Status Kunci") {
            val cfg = ConfigStore.get()
            if (!cfg.bandLockEnabled) "Tidak aktif"
            else if (snap.backend == BandBackendKind.NONE) "Tidak didukung"
            else when (AgentState.bandLockState) {
                "applied" -> "Aktif"
                "manual" -> "Perlu diatur manual lewat menu MTK"
                "unsupported" -> "Tidak didukung di perangkat ini"
                "reverted" -> "Dilepas otomatis (pemulihan aman)"
                "error" -> "Gagal"
                "off" -> "Tidak aktif"
                else -> AgentState.bandLockState.ifBlank { "Tidak aktif" }
            }
        }
        detailRow(status, "Metode Kunci") {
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
                    "Kunci band tidak didukung di perangkat ini. Tidak ada perubahan yang perlu dilakukan."
                !cfg.bandLockEnabled ->
                    "Kunci band tidak aktif — modem memakai semua band yang didukung."
                else -> "Kunci band aktif untuk ${BandLock.label(BandLock.parseCsv(cfg.bandLockBands))}. Pemulihan aman otomatis berjalan bila internet mati."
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
            "Batasi modem ke band 4G tertentu. Eksperimental — sinyal bisa hilang sementara dan kunci dilepas otomatis bila internet mati."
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
        switchSave(band, "Pulihkan Kunci Otomatis", "Terapkan ulang kunci bila modem pindah ke band di luar pilihan", c.bandLockReapply) { cfg, on ->
            cfg.copy(bandLockReapply = on)
        }
        row(band, "Metode Kunci Band", "Cara kunci band diterapkan", {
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
            chooseDialog("Metode Kunci Band", opts, cur) { idx ->
                if (saveConfig { it.copy(bandLockBackend = values[idx]) }) reloadSnap(false)
            }
        }
        row(band, "Pemulihan Aman Otomatis", "Batas tunggu sebelum kunci dilepas", {
            durationLabel(ConfigStore.get().bandLockFailSafeMs)
        }) {
            intDialog("Pemulihan Aman Otomatis (detik)", (ConfigStore.get().bandLockFailSafeMs / 1000).toInt(), 5..300) { n ->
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
            row(adv, "Perintah AT Reset", "Untuk melepas kunci band", { ConfigStore.get().bandAtResetCmd.ifBlank { "Belum diatur" } }) {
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
            "Kunci band LTE?",
            "Modem akan dibatasi ke ${BandLock.label(bands)}. Bila band tersebut tidak tersedia, sinyal bisa hilang; pemulihan aman akan melepas kunci bila internet mati.",
            "Terapkan"
        ) {
            val cfg = ConfigStore.get()
            runTask(label = "Menerapkan kunci band…", block = {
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
                            "Kunci band otomatis tidak tersedia di ROM ini. Tekan 'Buka Menu MTK' lalu pilih Band Mode, atau isi perintah AT di Mode Teknis."
                        )
                    }
                }
                reloadSnap(true)
            })
        }
    }

    private fun resetBands() {
        if (!requireRoot()) return
        confirmDialog("Reset ke semua band?", "Kunci band dilepas dan modem kembali memakai semua band yang didukung.", "Reset") {
            runTask(label = "Melepas kunci band…", block = {
                BandManager.resetBands(this, ConfigStore.get(), reconnect = true)
            }, onDone = { res ->
                if (res.ok) {
                    saveConfigSilent { it.copy(bandLockEnabled = false, bandLockBands = "") }
                    AgentState.bandLockState = "off"
                    AgentState.bandLockAppliedAt = 0L
                    AgentState.bandLockError = ""
                    syncChips(emptyList())
                    toast("Kunci band dilepas ke semua band")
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
