package com.modemagent.core

/** Mode pemulihan cepat: hanya mengubah field pemulihan otomatis. */
enum class Preset(val label: String, val description: String) {
    STABIL(
        "Seimbang",
        "Cek tiap 15 detik · pulih setelah 3× gagal · Auto Mode Pesawat 5 detik"
    ),
    AGRESIF(
        "Cepat Tanggap",
        "Cek tiap 5 detik · pulih setelah 1× gagal · Auto Mode Pesawat 2 detik"
    ),
    HEMAT(
        "Hemat",
        "Cek tiap 30 detik · pulih setelah 3× gagal · Auto Mode Pesawat 5 detik"
    );

    fun apply(base: Config): Config = when (this) {
        STABIL -> base.copy(
            probeIntervalMs = 15_000L,
            failuresBeforeRefresh = 3,
            airplaneHoldMs = 5_000L,
            refreshAttempts = 3,
            postRefreshBackoffMs = 20_000L,
            escalateReboot = true
        )
        AGRESIF -> base.copy(
            probeIntervalMs = 5_000L,
            failuresBeforeRefresh = 1,
            airplaneHoldMs = 2_000L,
            refreshAttempts = 2,
            postRefreshBackoffMs = 10_000L,
            escalateReboot = true
        )
        HEMAT -> base.copy(
            probeIntervalMs = 30_000L,
            failuresBeforeRefresh = 3,
            airplaneHoldMs = 5_000L,
            refreshAttempts = 1,
            postRefreshBackoffMs = 30_000L,
            escalateReboot = false
        )
    }
}
