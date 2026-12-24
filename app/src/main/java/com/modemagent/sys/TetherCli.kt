package com.modemagent.sys

/**
 * Root CLI executed through app_process:
 *
 *   CLASSPATH=<base.apk> app_process /system/bin com.modemagent.sys.TetherCli enable
 *
 * Calls the hidden IConnectivityManager.setUsbTethering(boolean) via ServiceManager.
 * As uid 0 the ConnectivityService permission check (TETHER_PRIVILEGED or
 * WRITE_SECURE_SETTINGS) passes regardless of what the ROM configures.
 * Only uses reflection + framework classes so it loads from our APK's DEX.
 */
object TetherCli {
    @JvmStatic
    fun main(args: Array<String>) {
        val enable = args.firstOrNull() != "disable"
        try {
            val serviceManager = Class.forName("android.os.ServiceManager")
            val binder = serviceManager.getMethod("getService", String::class.java)
                .invoke(null, "connectivity") as? android.os.IBinder
            if (binder == null) {
                println("TetherCli: connectivity service tidak ada")
                System.exit(2)
                return
            }
            val stub = Class.forName("android.net.IConnectivityManager\$Stub")
            val asInterface = stub.getMethod("asInterface", android.os.IBinder::class.java)
            val cm = asInterface.invoke(null, binder)
            val set = cm.javaClass.getMethod("setUsbTethering", java.lang.Boolean.TYPE)
            val rc = set.invoke(cm, enable)
            println("TetherCli: setUsbTethering($enable) -> $rc")
            System.exit(if ((rc as? Int) == 0) 0 else 1)
        } catch (t: Throwable) {
            println("TetherCli error: ${t.javaClass.simpleName}: ${t.message}")
            System.exit(3)
        }
    }
}
