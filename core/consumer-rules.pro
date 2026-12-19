# Receivers are named in the merged manifest; R8 keeps them through it.
# Shizuku starts the install service by its class name and constructor (D-014).
-keep class app.softfog.core.update.ShizukuInstallService { <init>(...); *; }
-keep class app.softfog.core.update.IShizukuInstaller { *; }
-keep class app.softfog.core.update.IShizukuInstaller$Stub { *; }
