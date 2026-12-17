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
import org.json.JSONObject

@TauriPlugin
class BatteryPlugin(private val activity: Activity) : Plugin(activity) {

    @Command
    fun getInfo(invoke: Invoke) {
        val result = JSObject()
        try {
            val bm = activity.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
            val intent = activity.registerReceiver(
                null,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            )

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
            var cycleCount: Any? = null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                intent != null &&
                intent.hasExtra(BatteryManager.EXTRA_CYCLE_COUNT)
            ) {
                val cycles = intent.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1)
                if (cycles >= 0) cycleCount = cycles
            }
            result.put("cycleCount", cycleCount ?: JSONObject.NULL)

            // 以下属性不支持时 targetSdk >= 28 会返回 Int.MIN_VALUE
            val capacity = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            result.put(
                "capacityPercent",
                if (capacity == Int.MIN_VALUE || capacity < 0) JSONObject.NULL else capacity
            )

            val chargeCounter = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
            result.put(
                "chargeCounterMah",
                if (chargeCounter == Int.MIN_VALUE || chargeCounter < 0) JSONObject.NULL
                else chargeCounter / 1000.0
            )

            val currentNow = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
            result.put(
                "currentNowMa",
                if (currentNow == Int.MIN_VALUE) JSONObject.NULL else currentNow / 1000.0
            )

            val currentAvg = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE)
            result.put(
                "currentAverageMa",
                if (currentAvg == Int.MIN_VALUE) JSONObject.NULL else currentAvg / 1000.0
            )

            val energy = bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_ENERGY_COUNTER)
            result.put(
                "energyMwh",
                if (energy == Long.MIN_VALUE || energy < 0) JSONObject.NULL else energy / 1_000_000.0
            )

            // Android 16 (API 36) 新增的属性：健康度百分比（满充容量 / 额定容量）。
            // 该常量目前仍是 Flagged API，public SDK 里没有，按 AOSP 定义的值 10 传入。
            var soh: Any? = null
            if (Build.VERSION.SDK_INT >= 36) {
                val value = bm.getIntProperty(10)
                if (value != Int.MIN_VALUE && value > 0 && value <= 100) soh = value
            }
            result.put("stateOfHealth", soh ?: JSONObject.NULL)

            result.put("isCharging", bm.isCharging)

            val chargeTime = bm.computeChargeTimeRemaining()
            result.put(
                "chargeTimeMinutes",
                if (chargeTime > 0) chargeTime / 60000.0 else JSONObject.NULL
            )

            result.put("manufacturer", Build.MANUFACTURER ?: "")
            result.put("brand", Build.BRAND ?: "")
            result.put("model", Build.MODEL ?: "")
            result.put("device", Build.DEVICE ?: "")
            result.put("androidRelease", Build.VERSION.RELEASE ?: "")
            result.put("sdkInt", Build.VERSION.SDK_INT)
            result.put("buildDisplay", Build.DISPLAY ?: "")

            invoke.resolve(result)
        } catch (e: Exception) {
            invoke.reject(e.message ?: "Failed to read battery info")
        }
    }
}
