package com.kupgukup.usbcablechecker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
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
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {
    private lateinit var statusView: TextView
    private lateinit var statusHintView: TextView
    private lateinit var batteryIndicator: TextView
    private lateinit var folderIndicator: TextView
    private lateinit var fastValue: TextView
    private lateinit var sourceValue: TextView
    private lateinit var voltageValue: TextView
    private lateinit var currentValue: TextView
    private lateinit var powerValue: TextView
    private lateinit var batteryLevelValue: TextView
    private lateinit var timeValue: TextView
    private lateinit var dataValue: TextView
    private lateinit var cableValue: TextView
    private lateinit var deviceValue: TextView
    private lateinit var dataCardView: LinearLayout
    private lateinit var chargeCardView: LinearLayout
    private lateinit var detailsView: TextView
    private lateinit var detailsButton: Button
    private var reportText = ""
    private var detailsExpanded = false
    private var usbStateInitialized = false
    private var usbConnected = false
    private var usbConfigured = false
    private var mtp = false
    private var ptp = false
    private var rndis = false
    private var midi = false
    private var accessory = false
    private val refreshHandler = Handler(Looper.getMainLooper())
    private val refreshLoop = object : Runnable {
        override fun run() {
            refresh()
            refreshHandler.postDelayed(this, 2000)
        }
    }

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == USB_STATE_ACTION) {
                updateUsbState(intent)
            } else if (intent.action == Intent.ACTION_POWER_DISCONNECTED || intent.action == UsbManager.ACTION_USB_DEVICE_DETACHED) {
                clearUsbState()
            }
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
            addAction(USB_STATE_ACTION)
        })
        refresh()
        refreshHandler.postDelayed(refreshLoop, 2000)
    }

    override fun onDestroy() {
        refreshHandler.removeCallbacks(refreshLoop)
        unregisterReceiver(usbReceiver)
        super.onDestroy()
    }

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(14))
            setBackgroundColor(COLOR_BACKGROUND)
        }
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(content)

        content.addView(TextView(this).apply {
            text = "USB Cable Checker"
            setTextColor(COLOR_TEXT)
            textSize = 29f
            setTypeface(typeface, Typeface.BOLD)
        })
        content.addView(TextView(this).apply {
            text = "Проверка зарядки и USB-подключения"
            setTextColor(COLOR_MUTED)
            textSize = 15f
            setPadding(0, dp(3), 0, dp(16))
        })

        val statusCard = card(COLOR_GREEN_DARK)
        statusView = TextView(this).apply {
            setTextColor(COLOR_GREEN_TEXT)
            textSize = 20f
            setTypeface(typeface, Typeface.BOLD)
        }
        statusHintView = TextView(this).apply {
            setTextColor(0xFFB8D8CF.toInt())
            textSize = 13f
            setPadding(0, dp(4), 0, 0)
        }
        val indicators = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(12), 0, 0)
        }
        batteryIndicator = indicator("▣  Батарея")
        folderIndicator = indicator("▱  Устройства")
        indicators.addView(batteryIndicator, weightParams())
        indicators.addView(folderIndicator, weightParams(start = 8))
        statusCard.addView(statusView)
        statusCard.addView(statusHintView)
        statusCard.addView(indicators)
        content.addView(statusCard, marginParams(bottom = 12))

        val chargeCard = card(COLOR_CARD)
        chargeCardView = chargeCard
        chargeCard.addView(sectionTitle("⚡  ЗАРЯДКА"))
        val grid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            showDividers = LinearLayout.SHOW_DIVIDER_NONE
        }
        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val sourceMetric = metricBox("Источник", "—")
        val voltageMetric = metricBox("Напряжение батареи", "—")
        sourceValue = sourceMetric.second
        voltageValue = voltageMetric.second
        row1.addView(sourceMetric.first, weightParams())
        row1.addView(voltageMetric.first, weightParams(start = 8))
        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val currentMetric = metricBox("Ток зарядки", "—")
        val powerMetric = metricBox("Мощность батареи", "—")
        currentValue = currentMetric.second
        powerValue = powerMetric.second
        row2.addView(currentMetric.first, weightParams(top = 10))
        row2.addView(powerMetric.first, weightParams(start = 8, top = 10))
        val row3 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val batteryLevelMetric = metricBox("Уровень батареи", "—")
        val timeMetric = metricBox("До 100% (оценка)", "—")
        batteryLevelValue = batteryLevelMetric.second
        timeValue = timeMetric.second
        row3.addView(batteryLevelMetric.first, weightParams(top = 10))
        row3.addView(timeMetric.first, weightParams(start = 8, top = 10))
        grid.addView(row1)
        grid.addView(row2)
        grid.addView(row3)
        chargeCard.addView(grid)
        fastValue = TextView(this).apply {
            setTextColor(COLOR_TEXT)
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(14), 0, 0)
        }
        chargeCard.addView(fastValue)
        val batterySettings = Button(this).apply {
            text = "Настройки лимита зарядки"
            isAllCaps = false
            setOnClickListener { openBatterySettings() }
        }
        chargeCard.addView(batterySettings, LinearLayout.LayoutParams(-1, dp(42)).apply { topMargin = dp(10) })
        content.addView(chargeCard, marginParams(bottom = 12))

        val dataCard = card(COLOR_CARD)
        dataCardView = dataCard
        dataCard.addView(sectionTitle("▣  КАБЕЛЬ И ДАННЫЕ"))
        dataValue = TextView(this).apply {
            setTextColor(COLOR_TEXT)
            textSize = 17f
            setTypeface(typeface, Typeface.BOLD)
        }
        cableValue = TextView(this).apply {
            setTextColor(COLOR_TEXT)
            textSize = 15f
            setPadding(0, dp(8), 0, 0)
        }
        deviceValue = TextView(this).apply {
            setTextColor(COLOR_MUTED)
            textSize = 14f
            setPadding(0, dp(5), 0, dp(10))
        }
        dataCard.addView(dataValue)
        dataCard.addView(cableValue)
        dataCard.addView(deviceValue)
        val usbSettings = Button(this).apply {
            text = "Открыть USB-настройки"
            isAllCaps = false
            setOnClickListener { openUsbSettings() }
        }
        dataCard.addView(usbSettings, LinearLayout.LayoutParams(-1, dp(42)))
        val laptopFiles = Button(this).apply {
            text = "Открыть файлы ноутбука"
            isAllCaps = false
            setOnClickListener { openLaptopFiles() }
        }
        dataCard.addView(laptopFiles, LinearLayout.LayoutParams(-1, dp(42)).apply { topMargin = dp(8) })
        content.addView(dataCard, marginParams(bottom = 12))

        detailsButton = Button(this).apply {
            text = "⌄  Подробности и ограничения"
            isAllCaps = false
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setTextColor(COLOR_MUTED)
            setBackgroundColor(0x00000000)
            setOnClickListener {
                detailsExpanded = !detailsExpanded
                detailsView.visibility = if (detailsExpanded) View.VISIBLE else View.GONE
                text = if (detailsExpanded) "⌃  Скрыть подробности" else "⌄  Подробности и ограничения"
            }
        }
        content.addView(detailsButton, LinearLayout.LayoutParams(-1, dp(46)))
        detailsView = TextView(this).apply {
            setTextColor(COLOR_MUTED)
            textSize = 13f
            setLineSpacing(0f, 1.12f)
            visibility = View.GONE
            setPadding(dp(12), 0, dp(12), dp(12))
        }
        content.addView(detailsView)

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val refreshButton = Button(this).apply {
            text = "↻  Обновить"
            isAllCaps = false
            setOnClickListener { refresh() }
        }
        val shareButton = Button(this).apply {
            text = "↗  Поделиться"
            isAllCaps = false
            setOnClickListener { shareReport() }
        }
        actions.addView(refreshButton, weightParams())
        actions.addView(shareButton, weightParams(start = 8))
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(actions, LinearLayout.LayoutParams(-1, dp(48)))
        return root
    }

    private fun refresh() {
        val battery = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val bm = getSystemService(BATTERY_SERVICE) as BatteryManager
        val usb = getSystemService(USB_SERVICE) as UsbManager
        val voltageMv = battery?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: -1
        val currentUa = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        } else Int.MIN_VALUE
        val plugged = battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val charging = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) in listOf(
            BatteryManager.BATTERY_STATUS_CHARGING, BatteryManager.BATTERY_STATUS_FULL
        )
        // BatteryManager can retain the last current value after unplugging.
        // Never present it as live charging data unless Android says charging is active.
        val currentMa = if (charging && currentUa != Int.MIN_VALUE && currentUa != 0) abs(currentUa) / 1000 else null
        // Напряжение батареи (не USB-входа!), поэтому и мощность — "мощность батареи".
        val batteryWatts = if (charging && voltageMv > 0 && currentMa != null) voltageMv / 1000.0 * currentMa / 1000.0 else null
        val source = when {
            !charging && plugged == 0 -> "Не подключено"
            plugged == BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            plugged == BatteryManager.BATTERY_PLUGGED_AC -> "Адаптер"
            plugged == BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Беспроводная"
            else -> "Не подключено"
        }
        val devices = usb.deviceList.values.toList()
        if (!usbStateInitialized) {
            registerReceiver(null, IntentFilter(USB_STATE_ACTION))?.let { updateUsbState(it) }
        }
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val chargeCounterUah = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER) else Long.MIN_VALUE
        val assessment = assessCharging(charging, batteryWatts)
        val measuredPower = batteryWatts?.let { "≈ %.1f Вт".format(Locale.US, it) } ?: "Нет данных"
        val currentDisplay = currentMa?.let { "≈ ${roundToTen(it)} мА" } ?: "Нет данных"
        val sessionMtp = usbConnected && mtp
        val sessionPtp = usbConnected && ptp
        val sessionRndis = usbConnected && rndis
        val sessionMidi = usbConnected && midi
        val sessionAccessory = usbConnected && accessory
        val dataConfirmed = devices.isNotEmpty() || (usbConnected && (usbConfigured || sessionMtp || sessionPtp || sessionRndis || sessionMidi || sessionAccessory))
        val dataMode = when {
            sessionMtp -> "MTP — передача файлов"
            sessionPtp -> "PTP — передача фото"
            sessionRndis -> "RNDIS — USB-интернет"
            sessionMidi -> "MIDI — музыкальное устройство"
            sessionAccessory -> "USB accessory"
            usbConnected && usbConfigured -> "USB подключён и настроен"
            usbConnected && devices.isNotEmpty() -> "USB host — устройство найдено"
            usbConnected -> "USB подключён, режим данных не выбран"
            else -> "Режим данных не обнаружен"
        }
        val cableText = when {
            !charging && !usbConnected && devices.isEmpty() -> "Кабель: не подключён"
            dataConfirmed -> "Кабель: линии данных работают"
            charging -> "Кабель: зарядка есть, линии данных не подтверждены"
            else -> "Кабель: подключён, проверка данных недоступна"
        }

        statusView.text = if (charging) "●  Идёт зарядка" else "○  Зарядка не идёт"
        statusView.setTextColor(if (charging) COLOR_GREEN_TEXT else 0xFFFFC46B.toInt())
        setChargeLedState(charging)
        statusHintView.text = if (charging) "Источник: $source  •  обновлено сейчас" else "Подключите кабель и обновите проверку"
        batteryIndicator.text = if (level >= 0) "▣  Батарея  $level%" else "▣  Батарея  нет данных"
        batteryIndicator.setTextColor(if (charging) COLOR_GREEN_TEXT else if (level in 1..20) COLOR_WARNING else COLOR_MUTED)
        folderIndicator.text = if (dataConfirmed) "▱  Устройства  доступ есть" else "▱  Устройства  нет доступа"
        folderIndicator.setTextColor(if (dataConfirmed) COLOR_LED_BLUE else COLOR_MUTED)
        // ИСПРАВЛЕНО: убран статичный префикс, чтобы не было "Быстрая зарядка обычная / ограниченная"
        fastValue.text = assessment.first.replaceFirstChar { it.uppercase() }
        fastValue.setTextColor(assessment.second)
        sourceValue.text = source
        voltageValue.text = if (voltageMv > 0) "%.2f В".format(Locale.US, voltageMv / 1000.0) else "Нет данных"
        currentValue.text = if (charging) currentDisplay else "Нет зарядки"
        powerValue.text = if (charging) measuredPower else "Нет зарядки"
        batteryLevelValue.text = if (level >= 0) "$level%" else "Нет данных"
        // ИСПРАВЛЕНО: передаём модуль тока и корректный chargeCounter
        timeValue.text = estimateTimeToFull(charging, level, scale, chargeCounterUah, currentUa)
        dataValue.text = if (dataConfirmed) "✓  Устройство данных найдено" else "—  Передача не подтверждена"
        dataValue.setTextColor(if (dataConfirmed) COLOR_GREEN_TEXT else COLOR_TEXT)
        cableValue.text = "$cableText\nРежим: $dataMode"
        cableValue.setTextColor(if (dataConfirmed) COLOR_GREEN_TEXT else COLOR_TEXT)
        setDataLedState(dataConfirmed)
        deviceValue.text = if (devices.isEmpty()) {
            "USB-устройств: 0  •  если нужен обмен файлами, выберите «Передача файлов» в USB-уведомлении"
        } else {
            "USB-устройств: ${devices.size}  •  ${devices.joinToString { it.productName ?: "USB-устройство" }}"
        }
        detailsView.text = "Без активной зарядки ток, мощность и время до 100% намеренно скрыты: BatteryManager иногда оставляет последнее значение после отключения. Паспортную мощность блока Android обычно не сообщает, поэтому приложение её не выдумывает.\n\nAndroid сообщает режим USB только после выбора функции в системном уведомлении. Сам кабель обычно не передаёт приложению название, скорость или максимальный ток — поэтому два разных кабеля могут дать одинаковые цифры.\n\nОбновлено: ${SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())}"
        reportText = buildReport(source, voltageMv, currentDisplay, measuredPower, timeValue.text.toString(), assessment.first, dataConfirmed, dataMode, cableText, devices.size)
    }

    private fun updateUsbState(intent: Intent) {
        usbStateInitialized = true
        usbConnected = intent.getBooleanExtra("connected", false)
        usbConfigured = intent.getBooleanExtra("configured", false)
        mtp = intent.getBooleanExtra("mtp", false)
        ptp = intent.getBooleanExtra("ptp", false)
        rndis = intent.getBooleanExtra("rndis", false)
        midi = intent.getBooleanExtra("midi", false)
        accessory = intent.getBooleanExtra("accessory", false)
    }

    private fun clearUsbState() {
        usbStateInitialized = true
        usbConnected = false
        usbConfigured = false
        mtp = false
        ptp = false
        rndis = false
        midi = false
        accessory = false
    }

    /**
     * Оценка времени до 100% только при валидных данных:
     * - активная зарядка,
     * - корректный chargeCounter (1–10 А·ч = 1_000_000–10_000_000 µAh),
     * - положительный ток,
     * - учёт КПД (0.85),
     * - отсечка бредовых значений (> 8 часов считаем недостоверными).
     * Если данные неполные — честно возвращаем "Оценка недоступна".
     */
    private fun estimateTimeToFull(
        charging: Boolean,
        level: Int,
        scale: Int,
        chargeCounterUah: Long,
        currentUa: Int
    ): String {
        if (level >= scale && scale > 0) return "Уже 100%"
        if (!charging || level < 0 || scale <= 0) return "Нет данных"
        if (currentUa == Int.MIN_VALUE || currentUa <= 0) return "Нет данных"

        val currentMa = currentUa / 1000.0

        // Нормальная ёмкость телефона: 1000–10000 мА·ч = 1_000_000–10_000_000 µAh.
        // Если chargeCounter вне диапазона — он врёт, оценку не строим.
        val capacityOk = chargeCounterUah in 1_000_000L..10_000_000L
        if (!capacityOk) return "Оценка недоступна"

        val remainingUah = chargeCounterUah * (scale - level) / scale
        val efficiency = 0.85
        val minutes = (remainingUah / 1000.0 / (currentMa * efficiency) * 60.0).toLong()

        if (minutes <= 0L || minutes > 8L * 60L) return "Оценка недоступна"
        return if (minutes < 60L) "≈ $minutes мин" else "≈ ${minutes / 60} ч ${minutes % 60} мин"
    }

    /**
     * Пороги пересчитаны под мощность БАТАРЕИ (а не входа).
     * Быстрая зарядка 18 Вт даёт на батарее ~7–9 Вт.
     */
    private fun assessCharging(charging: Boolean, batteryWatts: Double?): Pair<String, Int> = when {
        !charging -> "не работает" to 0xFFFFC46B.toInt()
        batteryWatts == null -> "данных недостаточно" to COLOR_MUTED
        batteryWatts >= 7.0 -> "вероятно быстрая" to C
        COLOR_GREEN_TEXT
        batteryWatts >= 3.0 -> "повышенная мощность" to 0xFFFFC46B.toInt()
        else -> "обычная / ограниченная" to 0xFFFFC46B.toInt()
    }

    private fun buildReport(source: String, voltageMv: Int, current: String, power: String, time: String, fast: String, data: Boolean, mode: String, cable: String, count: Int): String =
        "USB Cable Checker\nИсточник: $source\nНапряжение батареи: ${if (voltageMv > 0) "%.2f В".format(Locale.US, voltageMv / 1000.0) else "нет данных"}\nТок: $current\nМощность батареи: $power\nДо 100%: $time\nРежим зарядки: $fast\n$cable\nРежим данных: $mode\nПередача данных: ${if (data) "обнаружена" else "не подтверждена"}\nUSB-устройств: $count"

    private fun openUsbSettings() {
        runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) }
    }

    private fun openBatterySettings() {
        val batteryIntent = Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)
        runCatching { startActivity(batteryIntent) }
            .onFailure { openUsbSettings() }
    }

    private fun setDataLedState(active: Boolean) {
        val background = GradientDrawable().apply {
            setColor(if (active) COLOR_DATA_CARD_ACTIVE else COLOR_CARD)
            cornerRadius = dp(14).toFloat()
            if (active) setStroke(dp(2), COLOR_LED_BLUE) else setStroke(0, COLOR_CARD)
        }
        dataCardView.background = background
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            dataCardView.outlineSpotShadowColor = if (active) COLOR_LED_BLUE else COLOR_CARD
            dataCardView.outlineAmbientShadowColor = if (active) COLOR_LED_BLUE else COLOR_CARD
        }
        dataCardView.elevation = if (active) dp(10).toFloat() else 0f
    }

    private fun setChargeLedState(active: Boolean) {
        val background = GradientDrawable().apply {
            setColor(if (active) COLOR_CHARGE_CARD_ACTIVE else COLOR_CARD)
            cornerRadius = dp(14).toFloat()
            if (active) setStroke(dp(2), COLOR_LED_BLUE) else setStroke(0, COLOR_CARD)
        }
        chargeCardView.background = background
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            chargeCardView.outlineSpotShadowColor = if (active) COLOR_LED_BLUE else COLOR_CARD
            chargeCardView.outlineAmbientShadowColor = if (active) COLOR_LED_BLUE else COLOR_CARD
        }
        chargeCardView.elevation = if (active) dp(10).toFloat() else 0f
    }

    private fun openLaptopFiles() {
        // Android cannot launch Windows/Linux Explorer remotely. This opens the
        // system document picker; OEM file managers may expose an attached MTP/USB root here.
        val picker = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            putExtra("android.content.extra.SHOW_ADVANCED", true)
        }
        runCatching { startActivityForResult(picker, REQUEST_OPEN_USB_FILES) }
            .onFailure { openUsbSettings() }
    }

    private fun shareReport() {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "USB Cable Checker — отчёт")
            putExtra(Intent.EXTRA_TEXT, reportText)
        }
        startActivity(Intent.createChooser(intent, "Поделиться отчётом"))
    }

    private fun card(color: Int) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(14))
        background = GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(14).toFloat()
        }
    }

    private fun sectionTitle(text: String) = TextView(this).apply {
        this.text = text
        setTextColor(COLOR_MUTED)
        textSize = 13f
        setTypeface(typeface, Typeface.BOLD)
        setPadding(0, 0, 0, dp(10))
    }

    private fun indicator(text: String) = TextView(this).apply {
        this.text = text
        setTextColor(COLOR_MUTED)
        textSize = 13f
        setTypeface(typeface, Typeface.BOLD)
        setPadding(dp(10), dp(8), dp(10), dp(8))
        background = GradientDrawable().apply {
            setColor(0x222F414A)
            cornerRadius = dp(8).toFloat()
        }
    }

    private fun metricBox(label: String, initial: String): Pair<LinearLayout, TextView> {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(64)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                setColor(0xFF202B33.toInt())
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), 0xFF2D3B44.toInt())
            }
        }
        box.addView(TextView(this).apply {
            text = label
            setTextColor(COLOR_MUTED)
            textSize = 12f
        })
        val value = TextView(this).apply {
            text = initial
            setTextColor(COLOR_TEXT)
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(3), 0, 0)
        }
        box.addView(value)
        return box to value
    }

    private fun marginParams(bottom: Int = 0) = LinearLayout.LayoutParams(-1, -2).apply { this.bottomMargin = dp(bottom) }
    private fun weightParams(start: Int = 0, top: Int = 0) = LinearLayout.LayoutParams(0, -2, 1f).apply {
        marginStart = dp(start)
        topMargin = dp(top)
    }
    private fun roundToTen(value: Int): Int = ((value / 10.0).roundToInt() * 10).coerceAtLeast(0)
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val REQUEST_OPEN_USB_FILES = 2401
        private const val USB_STATE_ACTION = "android.hardware.usb.action.USB_STATE"
        private const val COLOR_BACKGROUND = 0xFF0F1318.toInt()
        private const val COLOR_CARD = 0xFF182027.toInt()
        private const val COLOR_DATA_CARD_ACTIVE = 0xFF142A3D.toInt()
        private const val COLOR_CHARGE_CARD_ACTIVE = 0xFF142A3D.toInt()
        private const val COLOR_LED_BLUE = 0xFF35AFFF.toInt()
        private const val COLOR_WARNING = 0xFFFFC46B.toInt()
        private const val COLOR_GREEN_DARK = 0xFF123F35.toInt()
        private const val COLOR_GREEN_TEXT = 0xFF8DE1C7.toInt()
        private const val COLOR_TEXT = 0xFFF0F5F4.toInt()
        private const val COLOR_MUTED = 0xFF9BB2B0.toInt()
    }
}
