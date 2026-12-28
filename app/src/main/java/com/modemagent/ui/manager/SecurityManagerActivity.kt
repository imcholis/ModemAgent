package com.modemagent.ui.manager

import com.modemagent.core.AiScanner
import com.modemagent.core.ConfigStore
import com.modemagent.core.Takeover
import com.google.android.material.button.MaterialButton

/** Manager Keamanan & Konflik: blokir panggilan, bersihkan konflik lama, analisa dengan AI. */
class SecurityManagerActivity : BaseManagerActivity() {
    private var conflicts: List<Takeover.Conflict> = emptyList()
    private var scanned = false
    private var resultText: String = "Belum ada pemeriksaan. Tekan Cari Konflik atau Analisa dengan AI."
    private var btnDisable: MaterialButton? = null

    override fun title(): String = "Keamanan & Konflik"

    override fun subtitle(): String {
        val cfg = ConfigStore.get()
        val c = when {
            !scanned -> "belum diperiksa"
            conflicts.isEmpty() -> "0 konflik"
            else -> "${conflicts.size} konflik"
        }
        return "Blokir panggilan ${if (cfg.rejectCalls) "aktif" else "nonaktif"} · $c"
    }

    override fun buildContent() {
        val c = ConfigStore.get()
        val call = card("Blokir Panggilan Masuk")
        switchSave(call, "Aktifkan Blokir Panggilan", "Cegah panggilan masuk menurunkan jaringan 4G ke 3G", c.rejectCalls) { cfg, on ->
            cfg.copy(rejectCalls = on)
        }

        val conflict = card(
            "Bersihkan Konflik Lama",
            "Cari script, modul, aplikasi, atau pengaturan lama yang bentrok dengan agent (mis. script Auto Mode Pesawat lama, ACC, MacroDroid, aplikasi tethering lama)."
        )
        infoRow(conflict, "Hasil") { resultText }
        val conflictButtons = addButtonRow(
            conflict,
            listOf(
                Triple("Cari Konflik", true) { runScan() },
                Triple("Nonaktifkan", false) { runTakeover() }
            )
        )
        btnDisable = conflictButtons.getOrNull(1)
        btnDisable?.isEnabled = conflicts.isNotEmpty()

        val ai = card("Analisa dengan AI", "Memakai layanan AI milik Anda sendiri (OpenAI-compatible). Alamat, kunci API, dan model diatur di Pengaturan › Layanan & Kredensial. Data perangkat (settings, isi script, modul, daftar package) dikirim ke layanan AI — isi script bisa memuat informasi sensitif; gunakan endpoint HTTPS yang tepercaya.")
        detailRow(ai, "Status AI") {
            val cfg = ConfigStore.get()
            if (cfg.aiBaseUrl.isNotBlank() && cfg.aiModel.isNotBlank()) "Siap dipakai" else "Belum diatur"
        }
        addButtonRow(
            ai,
            listOf(
                Triple("Mulai Analisa", false) { runAiScan() },
                Triple("Atur AI", false) { openSettings(credentials = true) }
            )
        )
    }

    private fun runScan() {
        if (!requireRoot()) return
        resultText = "Sedang mencari konflik…"
        runTask(block = { Takeover.scanOutcome() }, onDone = { outcome ->
            scanned = true
            if (!outcome.ok) {
                conflicts = emptyList()
                resultText = "Gagal memeriksa konflik: ${outcome.error}"
                btnDisable?.isEnabled = false
                toast("Gagal memeriksa konflik")
            } else {
                val list = outcome.conflicts
                conflicts = list
                resultText = if (list.isEmpty()) "Tidak ada konflik yang terdeteksi."
                else format(list) + "\n\nTekan 'Nonaktifkan' untuk membersihkan."
                btnDisable?.isEnabled = list.isNotEmpty()
                toast(if (list.isEmpty()) "Tidak ada konflik" else "${list.size} konflik ditemukan")
            }
        })
    }

    private fun runTakeover() {
        if (conflicts.isEmpty()) {
            toast("Cari konflik terlebih dahulu")
            return
        }
        if (!requireRoot()) return
        confirmDialog(
            "Nonaktifkan ${conflicts.size} item yang bentrok?",
            "File dipindahkan ke folder cadangan, modul/aplikasi dinonaktifkan, dan pengaturan dikembalikan. Tindakan ini bisa dikembalikan manual dari folder cadangan. Lanjutkan?",
            "Nonaktifkan",
            destructive = true
        ) {
            val items = conflicts
            resultText = "Sedang menonaktifkan konflik…"
            runTask(block = { Takeover.takeOverReport(this, items) }, onDone = { report ->
                scanned = true
                conflicts = report.failed
                btnDisable?.isEnabled = conflicts.isNotEmpty()
                resultText = report.lines.joinToString("\n") { "• $it" }
                toast(
                    when {
                        report.failed.isNotEmpty() -> "${report.failed.size} item gagal"
                        report.errorLines.isNotEmpty() -> "Pembersihan selesai dengan catatan gagal"
                        else -> "Pembersihan selesai"
                    }
                )
            })
        }
    }

    private fun runAiScan() {
        val cfg = ConfigStore.get()
        if (cfg.aiBaseUrl.isBlank() || cfg.aiModel.isBlank()) {
            toast("Atur Alamat Layanan AI dan Model AI di Pengaturan terlebih dahulu")
            return
        }
        if (!requireRoot()) return
        resultText = "AI sedang menganalisa… (bisa 10–40 detik)"
        runTask(block = { AiScanner.scan(cfg.aiBaseUrl, cfg.aiApiKey, cfg.aiModel) }, onDone = { out ->
            scanned = true
            when {
                !out.ok -> {
                    conflicts = emptyList()
                    resultText = "Analisa AI gagal: ${out.error}"
                }
                out.conflicts.isEmpty() -> {
                    conflicts = emptyList()
                    resultText = "AI tidak menemukan konflik yang jelas."
                }
                else -> {
                    conflicts = out.conflicts
                    btnDisable?.isEnabled = out.conflicts.isNotEmpty()
                    resultText = format(out.conflicts) + "\n\nTekan 'Nonaktifkan' untuk membersihkan."
                }
            }
        })
    }

    private fun format(list: List<Takeover.Conflict>): String =
        list.joinToString("\n") { c ->
            val risk = if (c.risk.isNotBlank()) " · risiko ${c.risk}" else ""
            val kind = when (c.kind) {
                "script" -> "script"
                "module" -> "modul"
                "package" -> "aplikasi"
                "setting" -> "pengaturan"
                "file" -> "file"
                else -> c.kind
            }
            "• [$kind] ${c.title}\n   ${c.detail}$risk"
        }
}
