package com.example.boost

import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import com.example.data.ClipsRepository
import com.example.model.ThermalLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class DeviceTelemetry(
    val batteryTempCelsius: Float = 33.0f,
    val batteryLevel: Int = 100,
    val isCharging: Boolean = false,
    val thermalLevel: ThermalLevel = ThermalLevel.COOL,
    val systemThermalStatus: Int = 0,
    val availRamMb: Long = 0L,
    val totalRamMb: Long = 1L,
    val availStorageGb: Float = 0f,
    val totalStorageGb: Float = 1f,
    val cleanableCacheBytes: Long = 0L
) {
    val usedRamMb: Long get() = (totalRamMb - availRamMb).coerceAtLeast(0L)
    val usedRamPercent: Int
        get() = if (totalRamMb > 0L) ((usedRamMb * 100L) / totalRamMb).toInt().coerceIn(0, 100) else 0
    val usedStoragePercent: Int
        get() = if (totalStorageGb > 0f) (((totalStorageGb - availStorageGb) / totalStorageGb) * 100f).toInt().coerceIn(0, 100) else 0
}

data class CleanReport(
    val cacheBytesFreed: Long,
    val backgroundAppsTrimmed: Int,
    val ramDeltaMb: Long,
    val tempAfterCelsius: Float
)

data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val isGame: Boolean,
    val iconBitmap: Bitmap?
)

data class BoostLaunchResult(
    val launched: Boolean,
    val appName: String,
    val trimmedCount: Int,
    val cacheBytesFreed: Long,
    val dndEnabled: Boolean
)

/**
 * Real Android device telemetry, thermal monitor, cache/temp cleaner,
 * background process trimmer, DND activator, and game launcher engine.
 */
class DeviceOptimizerEngine(private val context: Context) {

    companion object {
        val KNOWN_GAME_PACKAGES: Set<String> = setOf(
            "com.dts.freefireth",
            "com.dts.freefiremax",
            "com.pubg.imobile",
            "com.tencent.ig",
            "com.activision.callofduty.shooter",
            "com.garena.game.codm",
            "com.mojang.minecraftpe",
            "com.roblox.client",
            "com.supercell.clashofclans",
            "com.supercell.clashroyale",
            "com.supercell.brawlstars",
            "com.mobile.legends",
            "com.gameloft.android.ANMP.GloftA9HM",
            "com.miHoYo.GenshinImpact",
            "com.kitkagames.fallbuddies"
        )
    }

    fun readRealTelemetry(): DeviceTelemetry {
        val batteryIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()

        val rawTempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 330) ?: 330
        val tempC = (rawTempTenths / 10f).coerceIn(15f, 80f)

        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) ?: 100
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.coerceAtLeast(1) ?: 100
        val batteryPct = ((level * 100) / scale).coerceIn(0, 100)

        val plugState = batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val isCharging = plugState != 0

        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val sysThermal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { powerManager.currentThermalStatus }.getOrDefault(PowerManager.THERMAL_STATUS_NONE)
        } else {
            0
        }

        val thermalLevel = resolveThermalLevel(tempC, sysThermal)

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val availRamMb = memInfo.availMem / (1024L * 1024L)
        val totalRamMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(1L)

        val statFs = StatFs(Environment.getDataDirectory().path)
        val availStorageGb = statFs.availableBytes / (1024f * 1024f * 1024f)
        val totalStorageGb = (statFs.totalBytes / (1024f * 1024f * 1024f)).coerceAtLeast(1f)

        val cacheBytes = calculateCleanableBytes()

        return DeviceTelemetry(
            batteryTempCelsius = tempC,
            batteryLevel = batteryPct,
            isCharging = isCharging,
            thermalLevel = thermalLevel,
            systemThermalStatus = sysThermal,
            availRamMb = availRamMb,
            totalRamMb = totalRamMb,
            availStorageGb = availStorageGb,
            totalStorageGb = totalStorageGb,
            cleanableCacheBytes = cacheBytes
        )
    }

    fun resolveThermalLevel(tempCelsius: Float, systemThermalStatus: Int): ThermalLevel {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (systemThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE) return ThermalLevel.HOT
            if (systemThermalStatus == PowerManager.THERMAL_STATUS_MODERATE) return ThermalLevel.WARM
        }
        return when {
            tempCelsius >= 42.5f -> ThermalLevel.HOT
            tempCelsius >= 39.5f -> ThermalLevel.WARM
            tempCelsius >= 36.5f -> ThermalLevel.OPTIMAL
            else -> ThermalLevel.COOL
        }
    }

    /**
     * Real cache cleanup + orphaned partial clip cleanup + background process trim.
     */
    suspend fun cleanPhoneNow(excludePackage: String? = null): CleanReport = withContext(Dispatchers.IO) {
        val before = readRealTelemetry()

        val bytesFreed = clearAppCachesAndOrphans()
        val trimmedCount = trimBackgroundProcesses(excludePackage = excludePackage)
        System.gc()

        val after = readRealTelemetry()
        val ramDelta = (after.availRamMb - before.availRamMb).coerceAtLeast(0L)

        CleanReport(
            cacheBytesFreed = bytesFreed,
            backgroundAppsTrimmed = trimmedCount,
            ramDeltaMb = ramDelta,
            tempAfterCelsius = after.batteryTempCelsius
        )
    }

    /**
     * Trims background processes for non-system user apps (excluding this app and optional target game).
     */
    fun trimBackgroundProcesses(excludePackage: String? = null): Int {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val pm = context.packageManager
        val selfPkg = context.packageName

        val candidates = mutableSetOf<String>()

        // 1. Any currently reported background running processes
        runCatching {
            am.runningAppProcesses?.forEach { proc ->
                proc.pkgList?.forEach { pkg ->
                    if (pkg != selfPkg && pkg != excludePackage) {
                        candidates.add(pkg)
                    }
                }
            }
        }

        // 2. Installed launchable non-system apps visible via manifest <queries>
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        runCatching {
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(mainIntent, 0)
            }
            resolved.forEach { info ->
                val pkg = info.activityInfo?.packageName ?: return@forEach
                val appFlags = info.activityInfo?.applicationInfo?.flags ?: 0
                val isSystem = (appFlags and ApplicationInfo.FLAG_SYSTEM) != 0
                if (!isSystem && pkg != selfPkg && pkg != excludePackage) {
                    candidates.add(pkg)
                }
            }
        }

        var trimmed = 0
        candidates.forEach { pkg ->
            val ok = runCatching {
                am.killBackgroundProcesses(pkg)
                true
            }.getOrDefault(false)
            if (ok) trimmed++
        }
        return trimmed
    }

    suspend fun loadLaunchableApps(pinnedPackages: Set<String>): List<InstalledAppInfo> =
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val selfPkg = context.packageName
            val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)

            val resolved = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.queryIntentActivities(mainIntent, 0)
                }
            }.getOrDefault(emptyList())

            val seen = mutableSetOf<String>()
            val results = mutableListOf<InstalledAppInfo>()

            for (resolveInfo in resolved) {
                val pkg = resolveInfo.activityInfo?.packageName ?: continue
                if (pkg == selfPkg || !seen.add(pkg)) continue

                val appInfo = resolveInfo.activityInfo?.applicationInfo ?: continue
                val isTaggedGame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    appInfo.category == ApplicationInfo.CATEGORY_GAME
                } else {
                    @Suppress("DEPRECATION")
                    (appInfo.flags and ApplicationInfo.FLAG_IS_GAME) != 0
                }
                val isGame = isTaggedGame || pkg in KNOWN_GAME_PACKAGES || pkg in pinnedPackages
                val label = resolveInfo.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
                val iconBmp = runCatching { drawableToBitmap(resolveInfo.loadIcon(pm)) }.getOrNull()

                results.add(
                    InstalledAppInfo(
                        packageName = pkg,
                        appName = label,
                        isGame = isGame,
                        iconBitmap = iconBmp
                    )
                )
            }

            results.sortedWith(
                compareByDescending<InstalledAppInfo> { it.packageName in pinnedPackages }
                    .thenByDescending { it.isGame }
                    .thenBy { it.appName.lowercase() }
            )
        }

    fun isDndAccessGranted(): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return nm.isNotificationPolicyAccessGranted
    }

    suspend fun boostAndLaunchGame(
        app: InstalledAppInfo,
        closeBackgroundApps: Boolean,
        enableDnd: Boolean
    ): BoostLaunchResult = withContext(Dispatchers.IO) {
        val cacheFreed = clearAppCachesAndOrphans()
        val trimmed = if (closeBackgroundApps) {
            trimBackgroundProcesses(excludePackage = app.packageName)
        } else {
            0
        }

        var dndActivated = false
        if (enableDnd) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.isNotificationPolicyAccessGranted) {
                runCatching {
                    nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                    dndActivated = true
                }
            }
        }

        val launchIntent = context.packageManager.getLaunchIntentForPackage(app.packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        }

        val launched = if (launchIntent != null) {
            runCatching {
                context.startActivity(launchIntent)
                true
            }.getOrDefault(false)
        } else {
            false
        }

        BoostLaunchResult(
            launched = launched,
            appName = app.appName,
            trimmedCount = trimmed,
            cacheBytesFreed = cacheFreed,
            dndEnabled = dndActivated
        )
    }

    private fun calculateCleanableBytes(): Long {
        var total = 0L
        total += dirSize(context.cacheDir)
        context.externalCacheDir?.let { total += dirSize(it) }
        total += dirSize(context.codeCacheDir)
        return total
    }

    private fun clearAppCachesAndOrphans(): Long {
        var freed = 0L
        freed += deleteDirContents(context.cacheDir)
        context.externalCacheDir?.let { freed += deleteDirContents(it) }
        freed += deleteDirContents(context.codeCacheDir)

        // Clean any 0-byte orphaned recording files in app legacy folder
        runCatching {
            val dir = ClipsRepository(context).legacyOutputDir(context)
            dir.listFiles()?.forEach { file ->
                if (file.isFile && file.length() == 0L) {
                    file.delete()
                }
            }
        }
        return freed
    }

    private fun dirSize(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        var sum = 0L
        dir.listFiles()?.forEach { child ->
            sum += if (child.isDirectory) dirSize(child) else child.length()
        }
        return sum
    }

    private fun deleteDirContents(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        var freed = 0L
        dir.listFiles()?.forEach { child ->
            if (child.isDirectory) {
                freed += deleteDirContents(child)
                child.delete()
            } else {
                val len = child.length()
                if (child.delete()) freed += len
            }
        }
        return freed
    }

    private fun drawableToBitmap(drawable: Drawable): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return drawable.bitmap
        }
        val width = drawable.intrinsicWidth.coerceIn(48, 128)
        val height = drawable.intrinsicHeight.coerceIn(48, 128)
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bmp
    }
}
