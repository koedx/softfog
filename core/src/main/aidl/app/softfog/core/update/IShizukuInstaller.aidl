package app.softfog.core.update;

// The install service that Shizuku runs as the shell user (D-014).
interface IShizukuInstaller {
    // Reserved by Shizuku: called when the service is unbound with remove = true.
    void destroy() = 16777114;

    // Installs the APK read from apk (size bytes) with pm, then starts reopen (a component name) if
    // it is not empty and the install succeeded. Returns pm's output ("Success" or "Failure [...]").
    String install(in ParcelFileDescriptor apk, long size, String installer, String reopen) = 1;
}
