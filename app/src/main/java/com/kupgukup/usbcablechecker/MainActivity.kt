package com.kupgukup.usbcablechecker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbPort
import android.hardware.usb.UsbPortStatus
import android.hardware.usb.UsbManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class MainActivity : AppCompatActivity() {
    private lateinit var reportView: TextView
    private lateinit var statusView: TextView
    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            refresh()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildUi())
        registerReceiver(usbReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        })
        refresh()
    }

    override fun onDestroy() {
        unregisterReceiver(usbReceiver)
        super.onDestroy()
    }

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(18))
            setBackgroundColor(0xFF101418.toInt())
        }
        val title = TextView(this).apply {
            text = "USB Cable Checker"
            setTextColor(0xFFF3F7F7.toInt())
            textSize = 28f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val subtitle = TextView(this).apply {
            text = "Диагностика зарядки и USB-передачи"
            setTextColor(0xFF9BB2B0.toInt())
            textSize = 15f
            setPadding(0, dp(4), 0, dp(18))
        }
        statusView = TextView(this).apply {
            setTextColor(0xFF8DE1C7.toInt())
            textSize = 17f
            setPadding(dp(14), dp(14), dp(14), dp(14))
            setBackgroundColor(0xFF173B35.toInt())
        }
        reportView = TextView(this).apply {
            setTextColor(0xFFD7E1E0.toInt())
            textSize = 15f
            setLineSpacing(0f, 1.15f)
            setPadding(dp(2), dp(18), dp(2), dp(18))
        }
        val refresh = Button(this).apply {
            text = "Обновить"
            setOnClickListener { refresh() }
        }
        val share = Button(this).apply {
            text = "Поделиться отчётом"
            setOnClickListener { shareReport() }
        }
        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_HORIZONTAL
            addView(refresh, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) })
            addView(share, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(6) })
        }
        root.addView(title)
        root.addView(subtitle)
        root.addView(statusView)
        root.addView(ScrollView(this).apply { addView(reportView) }, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(buttons)
        return root
    }

    private fun refresh() {
        val battery = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val bm = getSystemService(BATTERY_SERVICE) as BatteryManager
        val usb = getSystemService(USB_SERVICE) as UsbManager
        val voltageMv = battery?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: -1
        val currentUa = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        } else -1
        val currentMa = if (currentUa != Int.MIN_VALUE && currentUa != 0) abs(currentUa) / 1000.0 else null
        val watts = if (voltageMv > 0 && currentMa != null) voltageMv / 1000.0 * currentMa / 1000.0 else null
        val plugged = battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val charging = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) in listOf(
            BatteryManager.BATTERY_STATUS_CHARGING, BatteryManager.BATTERY_STATUS_FULL
        )
        val powerSource = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_AC -> "сетевой адаптер"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "беспроводная зарядка"
            else -> "не подключено"
        }
        val devices = usb.deviceList.values.toList()
        val portLines = usbPortReport(usb)
        val dataAvailable = devices.isNotEmpty() || portLines.any { it.contains("data role", true) && !it.contains("unknown", true) }
        val fastEstimate = when {
            watts == null -> "не удалось оценить"
            watts >= 10.0 -> "вероятно быстрая (оценка по мощности)"
            watts >= 5.0 -> "повышенная мощность, протокол не подтверждён"
            else -> "обычная или ограниченная"
        }
        statusView.text = if (charging) "● Идёт зарядка" else "● Зарядка не подтверждена"
        reportView.text = buildString {
            appendLine("ПИТАНИЕ")
            appendLine("Источник: $powerSource")
            appendLine("Напряжение батареи: ${if (voltageMv > 0) "%.2f В".format(Locale.US, voltageMv / 1000.0) else "нет данных"}")
            appendLine("Ток: ${currentMa?.let { "%.0f мА".format(Locale.US, it) } ?: "нет данных"}")
            appendLine("Мощность: ${watts?.let { "%.1f Вт".format(Locale.US, it) } ?: "нет данных"}")
            appendLine("Быстрая зарядка: $fastEstimate")
            appendLine()
            appendLine("ПЕРЕДАЧА ДАННЫХ")
            appendLine(if (dataAvailable) "USB data: обнаружен доступный признак данных" else "USB data: устройство или роль данных не обнаружены")
            if (devices.isNotEmpty()) {
                appendLine("Устройства USB:")
                devices.forEach { appendLine("• ${it.manufacturerName ?: "USB"} ${it.productName ?: "устройство"}") }
            }
            portLines.forEach { appendLine(it) }
            appendLine()
            appendLine("Важно: приложение измеряет то, что сообщает Android. Оно не может достоверно определить максимальный ток кабеля, сертификацию USB-C или гарантированный режим USB Power Delivery. Для передачи файлов также нужно выбрать USB-режим на телефоне и поддержку MTP/USB host на компьютере или ТВ.")
            appendLine()
            append("Обновлено: ${SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())}")
        }
    }

    private fun usbPortReport(usb: UsbManager): List<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return listOf("Порт USB: детализация роли доступна с Android 10+")
        return runCatching {
            usb.getPorts().map { port: UsbPort ->
                val status: UsbPortStatus = usb.getPortStatus(port)
                val power = when (status.getCurrentPowerRole()) {
                    1 -> "source"
                    2 -> "sink"
                    else -> "unknown"
                }
                val data = when (status.getCurrentDataRole()) {
                    1 -> "host"
                    2 -> "device"
                    else -> "unknown"
                }
                "Порт ${port.getId()}: power role=$power, data role=$data"
            }.ifEmpty { listOf("USB-C порт: Android не вернул сведения о роли") }
        }.getOrElse { listOf("USB-порт: сведения недоступны на этом устройстве") }
    }

    private fun shareReport() {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "USB Cable Checker — отчёт")
            putExtra(Intent.EXTRA_TEXT, reportView.text.toString())
        }
        startActivity(Intent.createChooser(intent, "Отправить отчёт"))
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
