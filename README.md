# muse hub

multi-akun muse dalam satu apk. tiap akun = profil WebView sendiri (cookie & storage terisolasi).

## build di vps
1. install JDK 17 + Android SDK (platform android-34, build-tools 34)
2. set `ANDROID_HOME`, dan buat `local.properties` berisi `sdk.dir=/path/ke/android-sdk`
3. generate wrapper (sekali aja): `gradle wrapper --gradle-version 8.7`
4. `./gradlew assembleDebug`
5. apk: `app/build/outputs/apk/debug/app-debug.apk`

## catatan
- url muse default ada di `AccountStore.DEFAULT_URL`, atau ganti lewat menu setting.
- multi-profile butuh WebView yang support `MULTI_PROFILE` (Chromium baru). kalau device ga support, session kebagi dan app kasih peringatan.
- kalau build error di `ProfileManager.kt`, cek nama API `ProfileStore` / `WebViewCompat.setProfile` di versi `androidx.webkit` yang lu pakai, dan sesuaikan di file itu aja.
