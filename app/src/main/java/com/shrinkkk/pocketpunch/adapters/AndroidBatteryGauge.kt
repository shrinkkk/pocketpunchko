package com.shrinkkk.pocketpunch.adapters

import android.content.Context
import android.os.BatteryManager
import com.shrinkkk.pocketpunch.device.BatteryGauge

/** The phone's battery stands in for the device's two AAA cells. */
class AndroidBatteryGauge(private val context: Context) : BatteryGauge {
    override fun percent(): Int {
        val manager = context.getSystemService(BatteryManager::class.java)
        return manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    }
}
