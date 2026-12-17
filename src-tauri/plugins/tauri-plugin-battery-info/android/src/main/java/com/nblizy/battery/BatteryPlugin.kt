package com.nblizy.battery

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import app.tauri.annotation.Command
import app.tauri.annotation.TauriPlugin
import app.tauri.plugin.Invoke
import app.tauri.plugin.JSObject
import app.tauri.plugin.Plugin
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

@TauriPlugin
class BatteryPlugin(private val activity: Activity) : Plugin(activity) {

    /** 记录因系统权限被拒绝而拿不到的字段（如 BATTERY_PROPERTY_STATE_OF_HEALTH）。 */
    private val restricted = mutableListOf<String>()

    private fun safeIntProperty(bm: BatteryManager, id: Int, name: String): Int? =
        try {
            val v = bm.getIntProperty(id)
            if (v == Int.MIN_VALUE) null else v
        } catch (e: SecurityException) {
            if (!restricted.contains(name)) restricted.add(name)
            null
        } catch (t: Throwable) {
            null
        }

    private fun safeLongProperty(bm: BatteryManager, id: Int, name: String): Long? =
        try {
            val v = bm.getLongProperty(id)
            if (v == Long.MIN_VALUE) null else v
        } catch (e: SecurityException) {
            if (!restricted.contains(name)) restricted.add(name)
            null
        } catch (t: Throwable) {
            null
        }

    /** 读取内核 sysfs 节点（普通应用多数机型会被 SELinux 拒绝，失败即返回 null）。 */
    private fun readSysfs(vararg paths: String): String? {
        for (p in paths) {
            try {
                val f = File(p)
                if (!f.exists() || !f.canRead()) continue
                val text = f.readText().trim()
                if (text.isNotEmpty()) return text
            } catch (_: Throwable) {
                // ignore
            }
        }
        return null
    }

    private fun readSysfsLong(vararg paths: String): Long? =
        readSysfs(*paths)?.toLongOrNull()

    @Command
    fun getInfo(invoke: Invoke) {
        restricted.clear()
        val result = JSObject()
        try {
            val bm = activity.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
            val intent = activity.registerReceiver(
                null,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            )

            // ---- 以下字段来自粘性广播 ACTION_BATTERY_CHANGED，无需任何权限 ----
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            result.put(
                "level",
                if (level >= 0 && scale > 0) level * 100 / scale else -1
            )
            result.put("status", intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1)
            result.put("health", intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, -1) ?: -1)
            result.put("plugged", intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0)
            result.put(
                "present",
                intent?.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true) ?: true
            )

            val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
                ?: Int.MIN_VALUE
            result.put(
                "temperatureC",
                if (tempTenths == Int.MIN_VALUE) JSONObject.NULL else tempTenths / 10.0
            )
            result.put(
                "voltageMv",
                intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: -1
            )
            result.put(
                "technology",
                intent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY) ?: ""
            )

            // Android 14 (API 34) 起系统允许应用读取充电循环次数，
            // 但值是否存在取决于厂商 Health HAL 是否上报。
            var cycleCount: Int? = null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                intent != null &&
                intent.hasExtra(BatteryManager.EXTRA_CYCLE_COUNT)
            ) {
                val cycles = intent.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1)
                if (cycles >= 0) cycleCount = cycles
            }
            var cyclesSource: String? = null
            if (cycleCount == null) {
                val sys = readSysfsLong(
                    "/sys/class/power_supply/battery/cycle_count",
                    "/sys/class/power_supply/bms/cycle_count"
                )
                if (sys != null && sys >= 0) {
                    cycleCount = sys.toInt()
                    cyclesSource = "sysfs"
                }
            }
            result.put("cycleCount", cycleCount ?: JSONObject.NULL)
            result.put("cycleCountSource", cyclesSource ?: JSONObject.NULL)

            // ---- getIntProperty / getLongProperty ----
            // 部分属性在系统侧需要 BATTERY_STATS（签名/特权权限），普通应用调用会抛
            // SecurityException，因此逐项容错，避免单个字段失败导致整页空白。
            val capacity = safeIntProperty(bm, BatteryManager.BATTERY_PROPERTY_CAPACITY, "capacityPercent")
            result.put(
                "capacityPercent",
                if (capacity != null && capacity in 0..100) capacity else JSONObject.NULL
            )

            val chargeCounter = safeIntProperty(
                bm, BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER, "chargeCounterMah"
            )
            result.put(
                "chargeCounterMah",
                if (chargeCounter != null && chargeCounter > 0) chargeCounter / 1000.0
                else JSONObject.NULL
            )

            val currentNow = safeIntProperty(
                bm, BatteryManager.BATTERY_PROPERTY_CURRENT_NOW, "currentNowMa"
            )
            result.put(
                "currentNowMa",
                if (currentNow != null) currentNow / 1000.0 else JSONObject.NULL
            )

            val currentAvg = safeIntProperty(
                bm, BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE, "currentAverageMa"
            )
            result.put(
                "currentAverageMa",
                if (currentAvg != null) currentAvg / 1000.0 else JSONObject.NULL
            )

            val energy = safeLongProperty(
                bm, BatteryManager.BATTERY_PROPERTY_ENERGY_COUNTER, "energyMwh"
            )
            result.put(
                "energyMwh",
                if (energy != null && energy >= 0) energy / 1_000_000.0 else JSONObject.NULL
            )

            // Android 16 (API 36) 新增：健康度百分比（满充容量 / 额定容量）。
            // 该常量目前仍是 Flagged API，public SDK 里没有，按 AOSP 定义的值 10 传入；
            // 系统 flag 未开启时该属性会要求 BATTERY_STATS 权限并抛出 SecurityException。
            var soh: Int? = null
            var sohSource: String? = null
            if (Build.VERSION.SDK_INT >= 36) {
                val value = safeIntProperty(bm, 10, "stateOfHealth")
                if (value != null && value in 1..100) {
                    soh = value
                    sohSource = "system"
                }
            }
            // 拿不到时尝试从 sysfs 用 满充容量 / 设计容量 估算（多数机型无读取权限）
            if (soh == null) {
                val full = readSysfsLong(
                    "/sys/class/power_supply/battery/charge_full",
                    "/sys/class/power_supply/bms/charge_full"
                )
                val design = readSysfsLong(
                    "/sys/class/power_supply/battery/charge_full_design",
                    "/sys/class/power_supply/bms/charge_full_design"
                )
                if (full != null && design != null && full > 0 && design > 0) {
                    val pct = Math.round(full * 100.0 / design).toInt()
                    if (pct in 1..100) {
                        soh = pct
                        sohSource = "sysfs"
                        restricted.remove("stateOfHealth")
                    }
                }
            }
            result.put("stateOfHealth", soh ?: JSONObject.NULL)
            result.put("stateOfHealthSource", sohSource ?: JSONObject.NULL)

            // isCharging 走 BatteryStatsService，AOSP 未要求权限，但做个兜底
            var charging = false
            try {
                charging = bm.isCharging
            } catch (_: Throwable) {
                charging = (intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1) == 2
            }
            result.put("isCharging", charging)

            var chargeTime: Long? = null
            try {
                val t = bm.computeChargeTimeRemaining()
                if (t > 0) chargeTime = t
            } catch (e: SecurityException) {
                restricted.add("chargeTimeMinutes")
            } catch (_: Throwable) {
                // ignore
            }
            result.put(
                "chargeTimeMinutes",
                if (chargeTime != null) chargeTime / 60000.0 else JSONObject.NULL
            )

            result.put("manufacturer", Build.MANUFACTURER ?: "")
            result.put("brand", Build.BRAND ?: "")
            result.put("model", Build.MODEL ?: "")
            result.put("device", Build.DEVICE ?: "")
            result.put("androidRelease", Build.VERSION.RELEASE ?: "")
            result.put("sdkInt", Build.VERSION.SDK_INT)
            result.put("buildDisplay", Build.DISPLAY ?: "")
            result.put("restricted", JSONArray(restricted))

            invoke.resolve(result)
        } catch (e: Exception) {
            invoke.reject(e.message ?: "Failed to read battery info")
        }
    }
}
