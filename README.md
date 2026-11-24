# Orbit Launcher

An Android home-screen launcher inspired by the HyperOS launcher style (original code and artwork).

**Features in this version:** paged home screen, dock, swipe-up app drawer with search,
long-press menu (add/remove from home or dock, app info, uninstall), animated press effect,
wallpaper shows through, auto-adds newly installed apps. Requires Android 8.0+ (API 26).

## Get the APK (no Android Studio needed)

1. Create a new empty repository on GitHub.
2. Upload every file in this folder to it, including the hidden `.github` folder.
3. Open the repo's **Actions** tab, then **Build APK**. It starts on push; or click **Run workflow**.
4. When the run turns green (about 3-6 minutes), open it and download **orbit-launcher-debug-apk** from *Artifacts*.
5. Unzip it, copy `app-debug.apk` to your phone, and install it (allow "install unknown apps" when asked).
6. Press Home, choose **Orbit Launcher**, then **Always**.

If the build fails, open the failed step in Actions, copy the error text, and send it to Claude.
