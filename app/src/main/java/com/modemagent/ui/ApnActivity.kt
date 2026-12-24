package com.modemagent.ui

import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.switchmaterial.SwitchMaterial
import com.modemagent.R
import com.modemagent.core.Apn
import com.modemagent.core.ApnBackup
import com.modemagent.core.ApnOpResult
import com.modemagent.core.ApnPresets
import com.modemagent.core.ApnTarget
import com.modemagent.core.Config
import com.modemagent.core.ConfigStore
import com.modemagent.sys.ApnManager
import com.modemagent.ui.manager.ManagerDialogs
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * APN manager page opened from the "APN Manager" card in Pengaturan.
 * Lists APNs of the active SIM, supports add/edit/delete/select/apply, operator
 * presets, backup/restore + SAF import/export and setting the auto-guard target.
 * All mutations go through [ApnManager] (root ApnCli); without root the page is
 * read-only and shows why.
 */
class ApnActivity : AppCompatActivity() {
    companion object {
        internal fun friendlyErrorText(raw: String): String {
            val text = raw.trim()
            if (text.contains("Cannot run program", ignoreCase = true) ||
                (text.contains("su", ignoreCase = true) && text.contains("error=2", ignoreCase = true))
            ) {
                return "Perlu akses root"
            }
            return text.replace(" (provider menolak)", "")
                .replace("Butuh root", "Perlu akses root")
                .replace("butuh root", "perlu akses root")
        }
    }

    private lateinit var tvSub: TextView
    private lateinit var tvPreferred: TextView
    private lateinit var tvGuardSummary: TextView
    private lateinit var tvBackupSummary: TextView
    private lateinit var tvApnTech: TextView
    private lateinit var tvApnEmpty: TextView
    private lateinit var tvStatus: TextView
    private lateinit var rvList: RecyclerView
    private lateinit var adapter: ApnAdapter
    private lateinit var btnAdd: View
    private lateinit var btnPreset: View
    private lateinit var btnBackup: View
    private lateinit var btnRestore: View
    private lateinit var btnImport: View
    private lateinit var btnExport: View
    private lateinit var swApnGuard: SwitchMaterial
    private var suppressGuard = false

    private var snapshot = ApnManager.Snapshot()
    private var loading = false
    private val io: ExecutorService = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private val importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) importBackupFrom(uri)
    }
    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) exportBackupTo(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_apn)
        bindViews()
        setupListeners()
        load()
    }

    override fun onDestroy() {
        io.shutdownNow()
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun bindViews() {
        tvSub = findViewById(R.id.tvApnSub)
        tvPreferred = findViewById(R.id.tvApnPreferred)
        tvGuardSummary = findViewById(R.id.tvApnGuardSummary)
        tvBackupSummary = findViewById(R.id.tvApnBackupSummary)
        tvApnTech = findViewById(R.id.tvApnTech)
        tvApnEmpty = findViewById(R.id.tvApnEmpty)
        tvStatus = findViewById(R.id.tvApnStatus)
        rvList = findViewById(R.id.rvApnList)
        btnAdd = findViewById(R.id.btnApnAdd)
        btnPreset = findViewById(R.id.btnApnPreset)
        btnBackup = findViewById(R.id.btnApnBackup)
        btnRestore = findViewById(R.id.btnApnRestore)
        btnImport = findViewById(R.id.btnApnImport)
        btnExport = findViewById(R.id.btnApnExport)
        swApnGuard = findViewById(R.id.swApnGuard)
        UiTints.applySwitch(swApnGuard, this)
        adapter = ApnAdapter { apn -> onRowClick(apn) }
        rvList.layoutManager = LinearLayoutManager(this)
        rvList.adapter = adapter
    }

    private fun setupListeners() {
        findViewById<View>(R.id.btnApnBack).setOnClickListener { finish() }
        findViewById<View>(R.id.btnApnRefresh).setOnClickListener { load() }
        btnAdd.setOnClickListener { showEditDialog(null) }
        btnPreset.setOnClickListener { showPresetPicker() }
        btnBackup.setOnClickListener { confirmOrRunBackup() }
        btnRestore.setOnClickListener { confirmRestore() }
        btnImport.setOnClickListener { pickImport() }
        btnExport.setOnClickListener { pickExport() }
        swApnGuard.setOnCheckedChangeListener { _, checked ->
            if (suppressGuard) return@setOnCheckedChangeListener
            val c = ConfigStore.get()
            val next = c.copy(apnGuardEnabled = checked).sanitized()
            val errs = next.validate()
            if (errs.isNotEmpty()) {
                toast(errs.first())
                suppressGuard = true
                swApnGuard.isChecked = c.apnGuardEnabled
                suppressGuard = false
            } else {
                ConfigStore.update(next)
                toast(if (checked) "Pulihkan APN Otomatis aktif" else "Pulihkan APN Otomatis nonaktif")
            }
        }
    }

    // ------------------------------------------------------------------- load

    private fun load() {
        if (loading) return
        loading = true
        tvStatus.setTextColor(color(R.color.muted))
        tvStatus.text = "Memuat APN…"
        try {
            io.execute {
                val snap = try {
                    ApnManager.snapshot(this)
                } catch (t: Throwable) {
                    ApnManager.Snapshot(error = t.message ?: t.javaClass.simpleName)
                }
                try {
                    ApnManager.publishState(snap)
                } catch (_: Throwable) {
                }
                main.post {
                    if (isFinishing || isDestroyed) return@post
                    loading = false
                    snapshot = snap
                    render(snap)
                }
            }
        } catch (t: Throwable) {
            loading = false
            toast("Gagal memuat: ${t.message}")
        }
    }

    private fun render(snap: ApnManager.Snapshot) {
        val cfg = ConfigStore.get()
        suppressGuard = true
        swApnGuard.isChecked = cfg.apnGuardEnabled
        suppressGuard = false
        val root = if (snap.rootAvailable) "Root tersedia" else "Tanpa akses root"
        tvSub.text = if (snap.operatorName.isBlank()) "APN · $root" else "${snap.operatorName} · $root"

        val pref = snap.preferred
        tvPreferred.text = when {
            pref != null -> "${pref.name} (${pref.apn})"
            !snap.rootAvailable -> "Tidak dapat dibaca (perlu root)"
            else -> "Belum dipilih"
        }
        val target = if (cfg.apnGuardName.isBlank() && cfg.apnGuardApn.isBlank()) "target belum diatur"
        else "${cfg.apnGuardName.ifBlank { "-" }} (${cfg.apnGuardApn.ifBlank { "-" }})"
        tvGuardSummary.text = "${if (cfg.apnGuardEnabled) "Aktif" else "Nonaktif"} · $target"
        tvBackupSummary.text = if (snap.backupAt > 0) "${snap.backupCount} APN · ${timeAgo(snap.backupAt)}" else "Belum ada cadangan"

        if (cfg.techMode) {
            tvApnTech.visibility = android.view.View.VISIBLE
            val src = when (snap.source) { "provider" -> "sistem"; "root" -> "akses root"; else -> "—" }
            tvApnTech.text = "Sumber data: $src · akses root: ${if (snap.rootAvailable) "ya" else "tidak"}"
        } else {
            tvApnTech.visibility = android.view.View.GONE
        }

        adapter.submit(snap.apns, cfg)
        btnAdd.isEnabled = snap.rootAvailable
        btnPreset.isEnabled = snap.rootAvailable
        btnRestore.isEnabled = snap.rootAvailable && snap.backupAt > 0
        btnBackup.isEnabled = snap.rootAvailable && snap.apns.isNotEmpty()
        btnImport.isEnabled = snap.rootAvailable
        btnExport.isEnabled = snap.apns.isNotEmpty()

        if (snap.apns.isEmpty()) {
            tvApnEmpty.visibility = android.view.View.VISIBLE
            tvApnEmpty.text = if (snap.rootAvailable) "Belum ada APN untuk ditampilkan.\nTekan Tambah APN atau pilih Preset Operator."
            else "Belum ada APN untuk ditampilkan."
        } else {
            tvApnEmpty.visibility = android.view.View.GONE
        }

        if (snap.error.isNotBlank()) {
            val rootIssue = snap.error.contains("root", ignoreCase = true)
            tvStatus.setTextColor(color(if (rootIssue) R.color.muted else R.color.error))
            tvStatus.text = friendlyError(snap.error)
        } else {
            tvStatus.setTextColor(color(R.color.muted))
            tvStatus.text = "${snap.apns.size} APN · pilih baris untuk mengubah"
        }
    }

    private fun friendlyError(raw: String): String = friendlyErrorText(raw)

    // ---------------------------------------------------------------- actions

    private fun runOp(label: String, block: () -> ApnOpResult) {
        tvStatus.setTextColor(color(R.color.muted))
        tvStatus.text = label
        try {
            io.execute {
                val res = try {
                    block()
                } catch (t: Throwable) {
                    ApnOpResult(false, error = t.message ?: t.javaClass.simpleName)
                }
                main.post {
                    if (isFinishing || isDestroyed) return@post
                    if (res.ok) {
                        toast(res.message.ifBlank { "Berhasil" })
                        load()
                    } else {
                        val msg = "Gagal: ${res.error.ifBlank { "tidak diketahui" }}"
                        toast(msg)
                        tvStatus.setTextColor(color(R.color.error))
                        tvStatus.text = msg
                    }
                }
            }
        } catch (t: Throwable) {
            toast("Gagal: ${t.message}")
        }
    }

    private fun onRowClick(apn: Apn) {
        if (loading) return
        if (!snapshot.rootAvailable) {
            showInfoDialog(apn)
            return
        }
        val actions = arrayOf("Pilih & Terapkan", "Ubah", "Hapus", "Jadikan Target Pemulihan Otomatis", "Lihat Detail")
        MaterialAlertDialogBuilder(this)
            .setTitle(apn.name.ifBlank { "(tanpa nama)" })
            .setItems(actions) { _, which ->
                when (which) {
                    0 -> confirmSelect(apn)
                    1 -> showEditDialog(apn)
                    2 -> confirmDelete(apn)
                    3 -> setGuardTarget(apn)
                    4 -> showInfoDialog(apn)
                }
            }
            .showOverlay()
    }

    private fun confirmSelect(apn: Apn) {
        MaterialAlertDialogBuilder(this)
            .setTitle("Pilih APN ini?")
            .setMessage("Jadikan '${apn.name}' sebagai APN utama lalu terapkan sekarang (pemulihan koneksi jika agent aktif)?")
            .setNegativeButton("Batal", null)
            .setPositiveButton("Pilih & Terapkan") { _, _ ->
                runOp("Memilih & menerapkan APN…") { ApnManager.select(this, apn.id, applyNow = true) }
            }
            .showOverlay()
    }

    private fun confirmDelete(apn: Apn) {
        MaterialAlertDialogBuilder(this)
            .setTitle("Hapus APN?")
            .setMessage("Hapus '${apn.name}' (${apn.apn})? Cadangan otomatis dibuat sebelum menghapus.")
            .setNegativeButton("Batal", null)
            .setPositiveButton("Hapus") { _, _ ->
                runOp("Menghapus APN…") { ApnManager.delete(this, apn.id) }
            }
            .showOverlay(destructive = true)
    }

    private fun setGuardTarget(apn: Apn) {
        try {
            ApnManager.setGuardTarget(this, apn)
            toast("Target pemulihan otomatis disimpan: ${apn.name}")
            load()
        } catch (t: Throwable) {
            toast("Gagal menyimpan target: ${t.message}")
        }
    }

    private fun showInfoDialog(apn: Apn) {
        val msg = buildString {
            appendLine("Nama: ${apn.name}")
            appendLine("APN: ${apn.apn}")
            appendLine("Tipe: ${apn.type}")
            appendLine("Protokol: ${apn.protocol} / roaming ${apn.roamingProtocol}")
            appendLine("Kode Operator: ${apn.numeric} (MCC ${apn.mcc.ifBlank { "-" }}, MNC ${apn.mnc.ifBlank { "-" }})")
            if (apn.user.isNotBlank()) appendLine("Nama Pengguna: ${apn.user}")
            if (apn.proxy.isNotBlank() || apn.port.isNotBlank()) appendLine("Proksi: ${apn.proxy}:${apn.port}")
            if (apn.mmsc.isNotBlank()) appendLine("MMSC: ${apn.mmsc}")
            appendLine("APN aktif: ${apn.carrierEnabled} · bearer ${apn.bearer}")
            appendLine("ID: ${apn.id}")
            if (!snapshot.rootAvailable) append("\nButuh akses root untuk mengubah APN.")
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(apn.name.ifBlank { "(tanpa nama)" })
            .setMessage(msg)
            .setPositiveButton("Tutup", null)
            .showOverlay()
    }

    private fun showPresetPicker() {
        if (!snapshot.rootAvailable) {
            toast("Butuh akses root untuk menambah APN")
            return
        }
        val forSim = ApnPresets.forNumeric(snapshot.numeric)
        if (forSim.isEmpty()) {
            MaterialAlertDialogBuilder(this)
                .setTitle("Preset tidak tersedia")
                .setMessage("Belum ada preset untuk kode operator '${snapshot.numeric.ifBlank { "-" }}'. Tambah APN secara manual.")
                .setNegativeButton("Tutup", null)
                .setPositiveButton("Tambah Manual") { _, _ -> showEditDialog(null) }
                .showOverlay()
            return
        }
        val labels = forSim.map { "${it.operator} (${it.numeric}) · ${it.apn}" }.toTypedArray()
        MaterialAlertDialogBuilder(this)
            .setTitle("Preset operator SIM ini")
            .setItems(labels) { _, which ->
                showEditDialog(forSim[which].toApn())
            }
            .showOverlay()
    }

    private fun showEditDialog(existing: Apn?) {
        if (!snapshot.rootAvailable) {
            toast("Butuh akses root untuk menambah atau mengubah APN")
            return
        }
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_apn_edit, null)
        val base = existing ?: Apn()
        fun edit(id: Int): EditText = view.findViewById(id)
        edit(R.id.etApnName).setText(base.name)
        edit(R.id.etApnApn).setText(base.apn)
        edit(R.id.etApnType).setText(base.type)
        edit(R.id.etApnProtocol).setText(base.protocol)
        edit(R.id.etApnRoaming).setText(base.roamingProtocol)
        edit(R.id.etApnAuth).setText(base.authtype.toString())
        edit(R.id.etApnUser).setText(base.user)
        edit(R.id.etApnPass).setText(base.password)
        edit(R.id.etApnServer).setText(base.server)
        edit(R.id.etApnProxy).setText(base.proxy)
        edit(R.id.etApnPort).setText(base.port)
        edit(R.id.etApnMmsc).setText(base.mmsc)
        edit(R.id.etApnMmsProxy).setText(base.mmsproxy)
        edit(R.id.etApnMmsPort).setText(base.mmsport)
        edit(R.id.etApnBearer).setText(base.bearer.toString())
        view.findViewById<SwitchMaterial>(R.id.swApnCarrierEnabled).let {
            it.isChecked = base.carrierEnabled
            UiTints.applySwitch(it, this)
        }

        val title = if (existing == null) "Tambah APN" else "Ubah APN"
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(title)
            .setView(view)
            .setNegativeButton("Batal", null)
            .setPositiveButton("Simpan", null)
            .create()
        dialog.setOnShowListener {
            ManagerDialogs.styleButtons(dialog)
            ManagerDialogs.applyOverlay(dialog)
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val candidate = readForm(view, base)
                val errors = candidate.validate()
                if (errors.isNotEmpty()) {
                    toast(errors.first())
                    tvStatus.setTextColor(color(R.color.error))
                    tvStatus.text = "Tidak valid: " + errors.joinToString("; ")
                    return@setOnClickListener
                }
                dialog.dismiss()
                runOp(if (existing == null) "Menambah APN…" else "Menyimpan APN…") {
                    ApnManager.save(this, candidate)
                }
            }
        }
        dialog.show()
    }

    private fun readForm(view: View, base: Apn): Apn {
        fun s(id: Int): String = view.findViewById<EditText>(id).text.toString().trim()
        return base.copy(
            name = s(R.id.etApnName),
            apn = s(R.id.etApnApn),
            type = s(R.id.etApnType),
            protocol = s(R.id.etApnProtocol),
            roamingProtocol = s(R.id.etApnRoaming),
            authtype = s(R.id.etApnAuth).toIntOrNull() ?: 0,
            user = s(R.id.etApnUser),
            password = s(R.id.etApnPass),
            server = s(R.id.etApnServer),
            proxy = s(R.id.etApnProxy),
            port = s(R.id.etApnPort),
            mmsc = s(R.id.etApnMmsc),
            mmsproxy = s(R.id.etApnMmsProxy),
            mmsport = s(R.id.etApnMmsPort),
            carrierEnabled = view.findViewById<SwitchMaterial>(R.id.swApnCarrierEnabled).isChecked,
            bearer = s(R.id.etApnBearer).toIntOrNull() ?: 0
        ).normalized(snapshot.numeric)
    }

    private fun confirmOrRunBackup() {
        runOp("Membuat cadangan APN…") {
            if (ApnManager.backupNow(this)) ApnOpResult(true, message = "Cadangan APN dibuat")
            else ApnOpResult(false, error = "Gagal membuat cadangan (daftar APN kosong atau tidak terbaca)")
        }
    }

    private fun confirmRestore() {
        if (!snapshot.rootAvailable) {
            toast("Butuh akses root untuk memulihkan APN")
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Pulihkan cadangan APN?")
            .setMessage("APN yang hilang dari cadangan akan ditambahkan (tidak menimpa yang sudah ada) dan APN utama dipilih ulang. Cadangan saat ini disimpan ke ${com.modemagent.core.ApnBackup.PREV_FILE_NAME}.")
            .setNegativeButton("Batal", null)
            .setPositiveButton("Pulihkan") { _, _ ->
                runOp("Memulihkan cadangan…") { ApnManager.restoreBackup(this) }
            }
            .showOverlay()
    }

    // ------------------------------------------------------------ SAF backup

    private fun pickImport() {
        try {
            importLauncher.launch(arrayOf("application/json", "text/*", "*/*"))
        } catch (t: Throwable) {
            toast("Tidak bisa membuka pemilih file: ${t.message}")
        }
    }

    private fun pickExport() {
        try {
            exportLauncher.launch("modemagent-apn-backup.json")
        } catch (t: Throwable) {
            toast("Tidak bisa membuka pemilih file: ${t.message}")
        }
    }

    private fun importBackupFrom(uri: Uri) {
        tvStatus.text = "Mengimpor cadangan…"
        try {
            io.execute {
                val err = try {
                    val stream = contentResolver.openInputStream(uri)
                    val text = stream?.use { ConfigStore.readTextBounded(it, ApnBackup.MAX_BACKUP_BYTES) }
                    if (text == null) {
                        "File cadangan APN tidak bisa dibaca atau terlalu besar (maks ${ApnBackup.MAX_BACKUP_BYTES / 1024} KB)"
                    } else if (ApnManager.importBackup(this, text)) {
                        null
                    } else {
                        "File cadangan APN tidak valid"
                    }
                } catch (t: Throwable) {
                    "Gagal impor: ${t.message}"
                }
                main.post {
                    if (isFinishing || isDestroyed) return@post
                    if (err == null) {
                        toast("Cadangan diimpor — tekan Pulihkan untuk menerapkan")
                        load()
                    } else {
                        toast(err)
                        tvStatus.setTextColor(color(R.color.error))
                        tvStatus.text = err
                    }
                }
            }
        } catch (t: Throwable) {
            toast("Gagal: ${t.message}")
        }
    }

    private fun exportBackupTo(uri: Uri) {
        tvStatus.text = "Mengekspor cadangan…"
        try {
            io.execute {
                val err = try {
                    val text = ApnManager.exportText(this)
                    contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                        ?: throw IllegalStateException("Aliran keluaran tidak tersedia")
                    null
                } catch (t: Throwable) {
                    "Gagal ekspor: ${t.message}"
                }
                main.post {
                    if (isFinishing || isDestroyed) return@post
                    if (err == null) {
                        toast("Cadangan APN diekspor ke file")
                        load()
                    } else {
                        toast(err)
                        tvStatus.setTextColor(color(R.color.error))
                        tvStatus.text = err
                    }
                }
            }
        } catch (t: Throwable) {
            toast("Gagal: ${t.message}")
        }
    }

    // ---------------------------------------------------------------- helpers

    private fun MaterialAlertDialogBuilder.showOverlay(destructive: Boolean = false): AlertDialog {
        val dialog = create()
        dialog.setOnShowListener {
            ManagerDialogs.styleButtons(dialog, destructive)
            ManagerDialogs.applyOverlay(dialog)
        }
        dialog.show()
        return dialog
    }

    private fun color(res: Int): Int = ContextCompat.getColor(this, res)

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    private fun timeAgo(epochMs: Long): String {
        if (epochMs <= 0) return "-"
        val d = System.currentTimeMillis() - epochMs
        return when {
            d < 60_000L -> "${d / 1000} dtk lalu"
            d < 3_600_000L -> "${d / 60_000} mnt lalu"
            d < 86_400_000L -> "${d / 3_600_000} jam lalu"
            else -> SimpleDateFormat("dd MMM HH:mm", Locale("id", "ID")).format(Date(epochMs))
        }
    }

    private class ApnAdapter(private val onClick: (Apn) -> Unit) : RecyclerView.Adapter<ApnAdapter.VH>() {
        private var items: List<Apn> = emptyList()
        private var guardEnabled = false
        private var guardTarget = ApnTarget()

        fun submit(apns: List<Apn>, cfg: Config) {
            items = apns
            guardEnabled = cfg.apnGuardEnabled
            guardTarget = ApnTarget.fromConfig(cfg)
            notifyDataSetChanged()
        }

        class VH(view: View) : RecyclerView.ViewHolder(view) {
            val name: TextView = view.findViewById(R.id.tvApnName)
            val detail: TextView = view.findViewById(R.id.tvApnDetail)
            val badges: TextView = view.findViewById(R.id.tvApnBadges)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
            VH(LayoutInflater.from(parent.context).inflate(R.layout.item_apn, parent, false))

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val a = items[position]
            holder.name.text = a.name.ifBlank { "(tanpa nama)" }
            val extras = ArrayList<String>()
            if (a.user.isNotBlank()) extras.add("user ${a.user}")
            if (a.proxy.isNotBlank() || a.port.isNotBlank()) extras.add("proxy ${a.proxy}:${a.port}")
            val extraTxt = if (extras.isEmpty()) "" else " · " + extras.joinToString(" · ")
            holder.detail.text = "${a.apn} · ${a.type} · ${a.protocol}$extraTxt"
            val badges = ArrayList<String>()
            if (a.preferred) badges.add("Utama")
            if (a.current) badges.add("Aktif")
            if (guardEnabled && a.matchesTarget(guardTarget)) badges.add("Target Pemulihan")
            if (!a.carrierEnabled) badges.add("Nonaktif")
            holder.badges.text = badges.joinToString(" · ")
            holder.badges.visibility = if (badges.isEmpty()) android.view.View.GONE else android.view.View.VISIBLE
            holder.itemView.setOnClickListener { onClick(a) }
        }
    }
}
