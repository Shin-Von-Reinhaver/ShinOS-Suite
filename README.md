# ShinOS

Satu APK Android (`id.shinlaunch`) yang menggabungkan launcher ShinLaunch, keyboard ShinKey, ShinTools, ToolsWeb, ShinFile Manager, dan ShinManager.

## Isi
- **Launcher**: home, app drawer, widget, gesture, pencarian, backup, pengaturan.
- **Keyboard ShinKey**: aktifkan lewat pengaturan keyboard Android.
- **ShinManager**: penjelajah file (SAF), ZIP, trash, penampil file, pengelola aplikasi, clone APK. Dibuka dari Settings.
- **ShinTools / ToolsWeb**: utilitas offline. Dibuka dari Settings.

## Build
JDK 17, dari `apps/ShinLaunch`:
```bash
./gradlew :app:testDebugUnitTest :shinmanager:testDebugUnitTest :app:assembleDebug
```
APK: `app/build/outputs/apk/debug/app-debug.apk`

## Struktur
| Folder | Isi |
|---|---|
| `apps/ShinLaunch/app` | Aplikasi utama, termasuk keyboard |
| `apps/ShinLaunch/shinmanager` | Modul ShinManager |
| `apps/ShinKey` | Snapshot sumber lama (tidak ikut di-build) |
| `integrations/ToolsWeb` | Utilitas web kandidat integrasi |

Login Google: `apps/ShinLaunch/docs/GOOGLE_SETUP.md`. Lisensi: `THIRD_PARTY_NOTICES.md`.

## Batasan
- Operasi file lanjutan memerlukan izin "All files access"; mode SAF berjalan tanpanya.
- APK hasil clone memakai kunci tanda tangan lokal, sehingga sebagian aplikasi bisa tidak berfungsi.
