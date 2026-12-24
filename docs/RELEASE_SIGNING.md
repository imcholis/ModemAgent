# Release Signing Key

APK rilis ditandatangani dengan release key khusus (bukan debug keystore).

## Lokasi (tidak di-commit)

- Keystore: `signing/modem-agent-release.jks`
- Kredensial: `signing/keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`)
- Alias: `modemagent` (RSA 4096-bit)
- Keduanya masuk `.gitignore` (`signing/`, `*.jks`, `*.keystore`, `keystore.properties`). **Jangan pernah commit/push.**

## Build rilis

```bash
./scripts/build.sh :app:assembleRelease
# hasil: app/build/outputs/apk/release/app-release.apk (sudah ditandatangani, non-debuggable)
```

`app/build.gradle.kts` membaca `signing/keystore.properties` bila ada dan memakai `signingConfigs.release`. Di clone tanpa file tersebut, release build tetap jalan sebagai APK unsigned (tidak untuk dipublikasikan).

`scripts/verify.sh` memakai varian debug untuk unit/Robolectric test + lint; verifikasi artefak rilis dilakukan terpisah dengan `aapt dump badging` dan `apksigner verify --print-certs`.

## Kebijakan versi & rilis

- Versi stabil saat ini: **0.1.6.11** (versionCode 1).
- Perubahan kode rutin di-push ke `main` **tanpa** menaikkan versi dan **tanpa** membuat tag/release GitHub.
- Maintainer menaikkan versi dan membuat rilis hanya setelah pengujian; tidak ada auto-release.


## Backup & keamanan

- **Backup keystore + `keystore.properties` ke media offline yang aman.** Jika keystore hilang, tidak ada lagi APK yang bisa di-update di atas versi yang sudah terpasang — pengguna harus uninstall/reinstall untuk setiap rilis baru.
- Jangan bagikan keystore/kata sandi; siapa pun yang memegangnya bisa menandatangani APK yang diterima sebagai update oleh aplikasi ini.

## Catatan identitas aplikasi

Mulai 0.1.6.11 `applicationId` adalah `com.modemagent`, jadi APK baru terpasang sebagai aplikasi terpisah dan tidak meng-update in-place aplikasi dengan package lama. Ditandatangani release key baru `signing/modem-agent-release.jks` (CN=Modem Agent, RSA 4096); aplikasi dengan package lama memakai key terpisah.
