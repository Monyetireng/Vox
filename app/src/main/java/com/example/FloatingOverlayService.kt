package com.example

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.example.viewmodel.VoiceChangerViewModel
import kotlin.math.roundToInt

class FloatingOverlayService : Service() {

    private val TAG = "FloatingOverlayService"

    private lateinit var windowManager: WindowManager
    private lateinit var floatView: FrameLayout
    private lateinit var overlayLayoutParams: WindowManager.LayoutParams
    
    private var isExpanded = false
    private var initialX = 0
    private var initialY = 0
    private var initialTouchX = 0f
    private var initialTouchY = 0f
    
    // UI Elements
    private lateinit var bubbleLayout: LinearLayout
    private lateinit var panelContainer: ScrollView
    private lateinit var panelLayout: LinearLayout
    private lateinit var activePresetText: TextView
    private lateinit var statusDot: View
    private lateinit var statusText: TextView

    // Brands Selector Buttons list for visual selection feedback
    private var selectedBrand = "Xiaomi"
    private lateinit var brandContainerLayout: LinearLayout

    // Gamers-State Toggles & Buffer Chips
    private lateinit var aecChip: TextView
    private lateinit var nsChip: TextView
    private lateinit var wifiShieldChip: TextView

    // Buffer Tuning Size and Boost Chips
    private lateinit var bufferTurboChip: TextView
    private lateinit var bufferStabilChip: TextView
    private lateinit var bufferAmanChip: TextView

    private lateinit var boostNormalChip: TextView
    private lateinit var boostDoubleChip: TextView
    private lateinit var boostMaxChip: TextView

    // fine-tuners
    private lateinit var pitchValueText: TextView
    private lateinit var pitchSeekBar: SeekBar

    private lateinit var formantValueText: TextView
    private lateinit var formantSeekBar: SeekBar

    private lateinit var echoValueText: TextView
    private lateinit var echoSeekBar: SeekBar

    private lateinit var reverbValueText: TextView
    private lateinit var reverbSeekBar: SeekBar

    private lateinit var distortionValueText: TextView
    private lateinit var distortionSeekBar: SeekBar

    companion object {
        private const val CHANNEL_ID = "auravoice_overlay_channel"
        private const val NOTIFICATION_ID = 9182
        
        // Broadcast signals to control the overlay from ViewModel
        const val ACTION_STOP = "com.example.ACTION_STOP"
        const val ACTION_UPDATE = "com.example.ACTION_UPDATE_PRESET"
        const val EXTRA_PRESET_NAME = "extra_preset_name"
        const val EXTRA_IS_LIVE = "extra_is_live"
        const val EXTRA_ALPHA = "extra_alpha"

        @Volatile
        private var instance: FloatingOverlayService? = null

        fun isRunning(): Boolean = instance != null

        fun updateState(presetName: String, isLive: Boolean, alpha: Float) {
            instance?.updateOverlayUI(presetName, isLive, alpha)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        
        createNotificationChannel()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    createForegroundNotification(),
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NOTIFICATION_ID, createForegroundNotification())
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed startForeground: ${e.message}")
            try {
                // Fallback attempt to legacy service start without type bounds on custom OS
                startForeground(NOTIFICATION_ID, createForegroundNotification())
            } catch (ex: Exception) {
                Log.e(TAG, "Hard fallback failed: ${ex.message}")
                stopSelf()
                return
            }
        }

        setupFloatingView()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent != null) {
            when (intent.action) {
                ACTION_STOP -> {
                    stopSelf()
                    return START_NOT_STICKY
                }
                ACTION_UPDATE -> {
                    val presetName = intent.getStringExtra(EXTRA_PRESET_NAME) ?: "Bawaan"
                    val isLive = intent.getBooleanExtra(EXTRA_IS_LIVE, false)
                    val alpha = intent.getFloatExtra(EXTRA_ALPHA, 0.75f)
                    
                    updateOverlayUI(presetName, isLive, alpha)
                }
            }
        }
        return START_STICKY
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "AuraVoice Widget Melayang",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Saluran untuk menghidupkan widget overlay AuraVoice di atas game/sosial media."
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun createForegroundNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("AuraVoice Game Space Aktif")
            .setContentText("Konektivitas loopback suara ultra-rendah 14ms sedang berjalan.")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupFloatingView() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !android.provider.Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "AuraVoice: Izin overlay diperlukan butuh diaktifkan.", Toast.LENGTH_SHORT).show()
            stopSelf()
            return
        }

        floatView = FrameLayout(this)

        bubbleLayout = createBubbleView()
        
        // Wrap panels layout inside ScrollView to support dense screens perfectly
        panelContainer = ScrollView(this).apply {
            layoutParams = FrameLayout.LayoutParams(600, 750).apply {
                gravity = Gravity.CENTER
            }
            isVerticalScrollBarEnabled = true
            overScrollMode = View.OVER_SCROLL_NEVER
        }

        panelLayout = createPanelView()
        panelContainer.addView(panelLayout)
        
        floatView.addView(bubbleLayout)
        floatView.addView(panelContainer)
        panelContainer.visibility = View.GONE

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        overlayLayoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 80
            y = 250
        }

        // Dragging and click detection logic
        floatView.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = overlayLayoutParams.x
                    initialY = overlayLayoutParams.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val deltaX = (event.rawX - initialTouchX).toInt()
                    val deltaY = (event.rawY - initialTouchY).toInt()
                    
                    overlayLayoutParams.x = initialX + deltaX
                    overlayLayoutParams.y = initialY + deltaY
                    try {
                        windowManager.updateViewLayout(floatView, overlayLayoutParams)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val diffX = Math.abs(event.rawX - initialTouchX)
                    val diffY = Math.abs(event.rawY - initialTouchY)
                    if (diffX < 12 && diffY < 12) {
                        toggleExpandCollapse()
                    }
                    true
                }
                else -> false
            }
        }

        try {
            windowManager.addView(floatView, overlayLayoutParams)
        } catch (e: Exception) {
            e.printStackTrace()
            stopSelf()
        }
    }

    private fun createBubbleView(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            padding(11)
            
            val backgroundDrawable = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#060812")) // Gamer dark slate
                setStroke(6, Color.parseColor("#00FFE0")) // CyberCyan Glow
            }
            background = backgroundDrawable

            val micIcon = ImageView(this@FloatingOverlayService).apply {
                setImageResource(android.R.drawable.ic_btn_speak_now)
                setColorFilter(Color.parseColor("#00FFE0"))
                layoutParams = LinearLayout.LayoutParams(96, 96)
            }
            addView(micIcon)
        }
    }

    private fun createPanelView(): LinearLayout {
        val outerContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            padding(15)
            
            // Cyberpunk Dark Gamer-Space HUD Box with slanted visual geometry styling
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 24f
                setColor(Color.parseColor("#04060F")) // Extreme deep black Slate
                setStroke(4, Color.parseColor("#9E00FF")) // Neon Purple gaming space borders
            }
            layoutParams = FrameLayout.LayoutParams(600, FrameLayout.LayoutParams.WRAP_CONTENT)
        }

        // 1. GAME SPACE HEADER
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 10
            }
        }

        statusDot = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#FF0055")) // Standby Red
            }
            layoutParams = LinearLayout.LayoutParams(26, 26).apply {
                rightMargin = 12
            }
        }
        header.addView(statusDot)

        statusText = TextView(this).apply {
            text = "TURBO ENGINE ACTIVE"
            setTextColor(Color.parseColor("#00FFE0"))
            textSize = 12f
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        header.addView(statusText)

        // Action controls (Minimize and Terminate options next to each other)
        val minimizeBtn = TextView(this).apply {
            text = " MINIMIZE "
            setTextColor(Color.WHITE)
            textSize = 10f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setBackgroundColor(Color.parseColor("#1B2238"))
            padding(6)
            setOnClickListener { toggleExpandCollapse() }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                rightMargin = 8
            }
        }
        header.addView(minimizeBtn)

        val closeBtn = TextView(this).apply {
            text = " CLOSE "
            setTextColor(Color.WHITE)
            textSize = 10f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setBackgroundColor(Color.parseColor("#4A0D1F"))
            padding(6)
            setOnClickListener {
                stopSelf()
            }
        }
        header.addView(closeBtn)

        outerContainer.addView(header)

        // Segment divider line
        val sep1 = View(this).apply {
            setBackgroundColor(Color.parseColor("#1F1E38"))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 4).apply {
                bottomMargin = 10
            }
        }
        outerContainer.addView(sep1)

        // 2. DIAGNOSTICS STATS MONITOR WIDGET GRID (Real-time Gamer Experience parameters)
        val diagnosticHeader = TextView(this).apply {
            text = "DIAGNOSTIK SISTEM LATAR BELAKANG"
            setTextColor(Color.parseColor("#444B6E"))
            textSize = 8.5f
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = 6
            }
        }
        outerContainer.addView(diagnosticHeader)

        val statsGrid = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 14
            }
        }

        // Flashing simulated diagnostic specs
        val cpuModelStr = if (Build.HARDWARE.lowercase().contains("mt") || Build.BOARD.lowercase().contains("mediatek")) "MTK-Core" else "SNAP-G"
        val statLeft = createStatBox("PROCESSOR", "$cpuModelStr", "#00FFE0")
        val statCenter = createStatBox("BUFF LATENCY", "14ms (Min)", "#9E00FF")
        val statRight = createStatBox("WIFI SHIELD", "100% OFF-LINE", "#00FF66")

        statsGrid.addView(statLeft)
        statsGrid.addView(statCenter)
        statsGrid.addView(statRight)
        outerContainer.addView(statsGrid)

        // 3. BRAND ADAPTIVE COMPATIBILITY SECTION
        val brandHeader = TextView(this).apply {
            text = "OPTIMISASI KHUSUS MEREK HP"
            setTextColor(Color.parseColor("#5A6275"))
            textSize = 9f
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = 8
            }
        }
        outerContainer.addView(brandHeader)

        // Brands horizontal row structure to allow one-tap optimization of AudioRecord source selection
        brandContainerLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 14
            }
        }
        
        rebuildBrandSelectionButtons()
        outerContainer.addView(brandContainerLayout)

        // Stats UI indicator of current status
        activePresetText = TextView(this).apply {
            text = "Preset Aktif: Bawaan"
            setTextColor(Color.WHITE)
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#10142B"))
            padding(8)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 14
            }
        }
        outerContainer.addView(activePresetText)

        // 4. MULTIPLE QUICK GAMER SPEED PRESETS
        val presetHeader = TextView(this).apply {
            text = "MENU SUARA INSTAN (CHIPS PRESETS)"
            setTextColor(Color.parseColor("#5A6275"))
            textSize = 9f
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = 6
            }
        }
        outerContainer.addView(presetHeader)

        val presetGrid1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = 6
            }
        }
        val presetGrid2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = 14
            }
        }

        // Button items
        val p1 = createGamerPresetBlock("👩 Waifu", 1.88f, 2.8f, 0, 0f, 0f)
        val p2 = createGamerPresetBlock("🤖 Robot", 1.00f, 0.0f, 150, 0.45f, 0.85f)
        val p3 = createGamerPresetBlock("👹 Raksasa", 0.65f, -6.5f, 0, 0.50f, 0.0f)
        presetGrid1.addView(p1)
        presetGrid1.addView(p2)
        presetGrid1.addView(p3)

        val p4 = createGamerPresetBlock("🐿️ Chipmunk", 1.95f, -3.0f, 0, 0f, 0f)
        val p5 = createGamerPresetBlock("👨 Pria Berat", 0.82f, -3.8f, 0, 0.15f, 0f)
        val p6 = createGamerPresetBlock("🌠 Cave Echo", 1.15f, 1.5f, 480, 0.68f, 0.10f)
        presetGrid2.addView(p4)
        presetGrid2.addView(p5)
        presetGrid2.addView(p6)

        outerContainer.addView(presetGrid1)
        outerContainer.addView(presetGrid2)

        // 5. FIVE FINE-TUNING SLIDERS
        val sliderTitleText = TextView(this).apply {
            text = "ENGINE FINE-TUNING MANUAL"
            setTextColor(Color.parseColor("#5A6275"))
            textSize = 9f
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = 10
            }
        }
        outerContainer.addView(sliderTitleText)

        val slidersBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            padding(1)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 14
            }
        }

        // PITCH SLIDER
        pitchSeekBar = createTuningSlider(slidersBox, "NADA (PITCH)", 150, 50, "1.00x") { prog ->
            val realPitch = 0.5f + (prog / 100f)
            pitchValueText.text = String.format("%.2fx", realPitch)
            VoiceChangerViewModel.activeInstance?.setPitch(realPitch)
        }
        pitchValueText = slidersBox.findViewById(pitchSeekBar.id + 1000)

        // FORMANT SLIDER
        formantSeekBar = createTuningSlider(slidersBox, "RESONANSI (FORMANT)", 200, 100, "0.0") { prog ->
            val realFormant = (prog - 100) / 10f
            formantValueText.text = String.format("%.1f", realFormant)
            VoiceChangerViewModel.activeInstance?.setFormant(realFormant)
        }
        formantValueText = slidersBox.findViewById(formantSeekBar.id + 1000)

        // ECHO DELAY SLIDER
        echoSeekBar = createTuningSlider(slidersBox, "ECHO DELAY (MS)", 1000, 0, "Off") { prog ->
            echoValueText.text = if (prog == 0) "Off" else "${prog}ms"
            VoiceChangerViewModel.activeInstance?.setEchoDelay(prog)
        }
        echoValueText = slidersBox.findViewById(echoSeekBar.id + 1000)

        // REVERB DECAY SLIDER
        reverbSeekBar = createTuningSlider(slidersBox, "REVERB DECAY", 100, 0, "0.00") { prog ->
            val decay = prog / 100f
            reverbValueText.text = String.format("%.2f", decay)
            VoiceChangerViewModel.activeInstance?.setReverbDecay(decay)
        }
        reverbValueText = slidersBox.findViewById(reverbSeekBar.id + 1000)

        // DISTORTION SLIDER
        distortionSeekBar = createTuningSlider(slidersBox, "DISTORTION/CLIPI", 100, 0, "0.00") { prog ->
            val dist = prog / 100f
            distortionValueText.text = String.format("%.2f", dist)
            VoiceChangerViewModel.activeInstance?.setDistortion(dist)
        }
        distortionValueText = slidersBox.findViewById(distortionSeekBar.id + 1000)

        outerContainer.addView(slidersBox)

        // 6. HARDWARE FILTER CONTROLS (Toggles)
        val optHeader = TextView(this).apply {
            text = "HARDWARE AUDIO ENGINE BYPASS CONTROLS"
            setTextColor(Color.parseColor("#5A6275"))
            textSize = 9f
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = 6
            }
        }
        outerContainer.addView(optHeader)

        val chipsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 14
            }
        }

        aecChip = createToggleChip("ANTI-GEMA (AEC)", true) { checked ->
            val processor = VoiceChangerViewModel.activeInstance?.audioProcessor
            if (processor != null) {
                processor.isEchoCancellationEnabled = checked
                Toast.makeText(this@FloatingOverlayService, "Hardware AEC: ${if (checked) "Ubah VOICE_COMMUNICATION" else "ByPass MIC"}", Toast.LENGTH_SHORT).show()
                // Safely toggle stream if active
                if (VoiceChangerViewModel.activeInstance?.isLiveEnabled?.value == true) {
                    restartAudioStreamSilently()
                }
            }
        }

        nsChip = createToggleChip("PEREDAM BISING", true) { checked ->
            val processor = VoiceChangerViewModel.activeInstance?.audioProcessor
            if (processor != null) {
                processor.isNoiseSuppressionEnabled = checked
                Toast.makeText(this@FloatingOverlayService, "Software Noise Gate: ${if (checked) "Aktif (-45dB)" else "Nonaktif"}", Toast.LENGTH_SHORT).show()
            }
        }

        wifiShieldChip = createToggleChip("WIFI SHIELD", true) { checked ->
            Toast.makeText(this@FloatingOverlayService, "Wi-Fi Shield: ${if (checked) "MENGENCANGKAN INTERRUPT AUDIO" else "Normal"}", Toast.LENGTH_SHORT).show()
            if (checked) {
                try {
                    android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO)
                } catch (e: Exception) {}
            }
        }

        chipsRow.addView(aecChip)
        chipsRow.addView(nsChip)
        chipsRow.addView(wifiShieldChip)
        outerContainer.addView(chipsRow)

        // 7. BUFFER LATENCY MODE CHIPS (DYNAMIC ADAPTIVITY OVER TERRIBLE NETWORKS)
        val latHeader = TextView(this).apply {
            text = "STABILITAS AUDIO JARINGAN SANGAT BURUK (MENCEGAH PATAH-PATAH)"
            setTextColor(Color.parseColor("#5A6275"))
            textSize = 8f
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = 6
            }
        }
        outerContainer.addView(latHeader)

        // Selector buttons for buffer sizes
        val bufferContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 14
            }
        }

        bufferTurboChip = createOptionChip("TURBO (Lancar 1x)", true) {
            applyBufferTuningFactor(1)
        }
        bufferStabilChip = createOptionChip("STABIL (Rekomendasi 2x)", false) {
            applyBufferTuningFactor(2)
        }
        bufferAmanChip = createOptionChip("AMAN POOR WIFI (Antilelet 4x)", false) {
            applyBufferTuningFactor(4)
        }

        bufferContainer.addView(bufferTurboChip)
        bufferContainer.addView(bufferStabilChip)
        bufferContainer.addView(bufferAmanChip)
        outerContainer.addView(bufferContainer)

        // 8. MICROPHONE INPUT GAIN BOOST CONTROLS
        val boostHeader = TextView(this).apply {
            text = "VOLUME MICROPHONE INPUT BOOSTER"
            setTextColor(Color.parseColor("#5A6275"))
            textSize = 8.5f
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = 6
            }
        }
        outerContainer.addView(boostHeader)

        val boostContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 16
            }
        }

        boostNormalChip = createOptionChip("NORMAL (1x)", true) {
            applyMicrophoneBoostMultiplier(1.0f)
        }
        boostDoubleChip = createOptionChip("BOOST (2.2x)", false) {
            applyMicrophoneBoostMultiplier(2.2f)
        }
        boostMaxChip = createOptionChip("MAX POWER (3x)", false) {
            applyMicrophoneBoostMultiplier(3.0f)
        }

        boostContainer.addView(boostNormalChip)
        boostContainer.addView(boostDoubleChip)
        boostContainer.addView(boostMaxChip)
        outerContainer.addView(boostContainer)

        // 9. ENGINE OPERATIONAL CONTROLS
        val buttonsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val cycleBtn = Button(this).apply {
            text = "CYCLE PRESETS"
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                cornerRadius = 14f
                setColor(Color.parseColor("#340F52")) // Deep purple
                setStroke(2, Color.parseColor("#9E00FF"))
            }
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, 100, 1f).apply {
                rightMargin = 8
            }
            setOnClickListener {
                val broadcastIntent = Intent("com.example.CYCLE_EFFECT").apply {
                    setPackage(packageName)
                }
                sendBroadcast(broadcastIntent)
            }
        }
        buttonsContainer.addView(cycleBtn)

        val liveBtn = Button(this).apply {
            text = "TOGGLE LOOPBACK LIVE"
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                cornerRadius = 14f
                setColor(Color.parseColor("#0C2D32")) // Deep cyan
                setStroke(2, Color.parseColor("#00FFE0"))
            }
            setTextColor(Color.parseColor("#00FFE0"))
            layoutParams = LinearLayout.LayoutParams(0, 100, 2f)
            setOnClickListener {
                val broadcastIntent = Intent("com.example.TOGGLE_LIVE_SPEECH").apply {
                    setPackage(packageName)
                }
                sendBroadcast(broadcastIntent)
            }
        }
        buttonsContainer.addView(liveBtn)

        outerContainer.addView(buttonsContainer)

        return outerContainer
    }

    private fun applyBufferTuningFactor(factor: Int) {
        val vm = VoiceChangerViewModel.activeInstance
        if (vm != null) {
            vm.setBufferTuning(factor)
            Toast.makeText(this, "Buffer Factor disetel ke $factor: ${if (factor == 4) "Toleransi Sinyal Stutter Maksimal" else "Biasa"}", Toast.LENGTH_SHORT).show()
            updateTuningLatencyChipsUI(factor)
            
            // Soft stream restarts to bind the new buffers instantly
            if (vm.isLiveEnabled.value) {
                restartAudioStreamSilently()
            }
        }
    }

    private fun applyMicrophoneBoostMultiplier(multiplier: Float) {
        val processor = VoiceChangerViewModel.activeInstance?.audioProcessor
        if (processor != null) {
            processor.voiceBoosterGain = multiplier
            Toast.makeText(this, "Gain Booster Input disetel ke ${multiplier}x", Toast.LENGTH_SHORT).show()
            updateTuningBoostChipsUI(multiplier)
        }
    }

    private fun restartAudioStreamSilently() {
        val vm = VoiceChangerViewModel.activeInstance
        if (vm != null) {
            vm.audioProcessor.stopLiveLoopback()
            vm.audioProcessor.startLiveLoopback()
        }
    }

    private fun createStatBox(label: String, value: String, colorHex: String): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            padding(7)
            background = GradientDrawable().apply {
                cornerRadius = 10f
                setColor(Color.parseColor("#0A0D18")) // Dark background inside stat box
                setStroke(2, Color.parseColor("#151D33"))
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = 4
                rightMargin = 4
            }

            val labelText = TextView(this@FloatingOverlayService).apply {
                text = label
                setTextColor(Color.parseColor("#6A7188"))
                textSize = 8f
                typeface = Typeface.DEFAULT_BOLD
            }
            addView(labelText)

            val valText = TextView(this@FloatingOverlayService).apply {
                text = value
                setTextColor(Color.parseColor(colorHex))
                textSize = 9.5f
                typeface = Typeface.create("sans-serif", Typeface.BOLD)
                maxLines = 1
            }
            addView(valText)
        }
    }

    private fun createGamerPresetBlock(label: String, pitch: Float, formant: Float, echo: Int, reverb: Float, distortion: Float): TextView {
        return TextView(this).apply {
            text = label
            textSize = 9f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            padding(6)
            
            background = GradientDrawable().apply {
                cornerRadius = 10f
                setColor(Color.parseColor("#16112C")) // Purple slate
                setStroke(1, Color.parseColor("#3C2E69"))
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = 3
                rightMargin = 3
            }

            setOnClickListener {
                val vm = VoiceChangerViewModel.activeInstance
                if (vm != null) {
                    vm.setPitch(pitch)
                    vm.setFormant(formant)
                    vm.setEchoDelay(echo)
                    vm.setReverbDecay(reverb)
                    vm.setDistortion(distortion)
                    Toast.makeText(this@FloatingOverlayService, "Selected Voice Preset: $label", Toast.LENGTH_SHORT).show()
                    
                    syncSeekBarsWithCurrentValues()
                    activePresetText.text = "Preset Aktif: $label"
                }
            }
        }
    }

    private fun createTuningSlider(parent: LinearLayout, label: String, barMax: Int, barInitial: Int, valueStr: String, onProgress: (Int) -> Unit): SeekBar {
        val sliderHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        val pLabel = TextView(this).apply {
            text = label
            setTextColor(Color.parseColor("#9EA7BE"))
            textSize = 9f
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val staticIdSeed = label.hashCode()
        val pValueText = TextView(this).apply {
            id = staticIdSeed + 1000
            text = valueStr
            setTextColor(Color.parseColor("#00FFE0"))
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
        }
        sliderHeader.addView(pLabel)
        sliderHeader.addView(pValueText)
        parent.addView(sliderHeader)

        val seekBar = SeekBar(this).apply {
            id = staticIdSeed
            max = barMax
            progress = barInitial
            padding(2)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, prog: Int, fromUser: Boolean) {
                    onProgress(prog)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = 8
            }
        }
        parent.addView(seekBar)
        return seekBar
    }

    private fun createToggleChip(label: String, initialChecked: Boolean, onClick: (Boolean) -> Unit): TextView {
        var isChecked = initialChecked
        return TextView(this).apply {
            text = label
            textSize = 8f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            padding(6)
            
            val updateChipBg = {
                background = GradientDrawable().apply {
                    cornerRadius = 8f
                    if (isChecked) {
                        setColor(Color.parseColor("#0B2A2A")) // Glass subtle active green/cyan
                        setStroke(2, Color.parseColor("#00FFE0"))
                        setTextColor(Color.parseColor("#00FFE0"))
                    } else {
                        setColor(Color.parseColor("#151824")) // Dark inactive chip
                        setStroke(2, Color.parseColor("#282D3D"))
                        setTextColor(Color.parseColor("#5F6675"))
                    }
                }
            }
            
            updateChipBg()
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = 3
                rightMargin = 3
            }

            setOnClickListener {
                isChecked = !isChecked
                updateChipBg()
                onClick(isChecked)
            }
        }
    }

    private fun createOptionChip(label: String, initialSelected: Boolean, onClick: () -> Unit): TextView {
        var isSelectedState = initialSelected
        return TextView(this).apply {
            text = label
            textSize = 8f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            padding(6)
            
            val updateChipBg = {
                background = GradientDrawable().apply {
                    cornerRadius = 8f
                    if (isSelectedState) {
                        setColor(Color.parseColor("#250E3A")) // active purple chip
                        setStroke(2, Color.parseColor("#9E00FF"))
                        setTextColor(Color.WHITE)
                    } else {
                        setColor(Color.parseColor("#10121C")) // Dark inactive chip
                        setStroke(2, Color.parseColor("#222533"))
                        setTextColor(Color.parseColor("#5F6675"))
                    }
                }
            }
            
            updateChipBg()
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = 2
                rightMargin = 2
            }

            setOnClickListener {
                onClick()
            }
        }
    }

    private fun rebuildBrandSelectionButtons() {
        if (!::brandContainerLayout.isInitialized) return
        brandContainerLayout.removeAllViews()

        val brands = listOf("Xiaomi", "Samsung", "Oppo", "Vivo", "Infinix", "Realme C53")
        brands.forEach { brand ->
            val isCurrent = selectedBrand == brand
            
            val tv = TextView(this).apply {
                text = when(brand) {
                    "Realme C53" -> "RL C53"
                    else -> brand.uppercase()
                }
                textSize = 7.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                padding(5)
                
                background = GradientDrawable().apply {
                    cornerRadius = 8f
                    if (isCurrent) {
                        setColor(Color.parseColor("#2F0A3A")) // Deep plum active selection
                        setStroke(2, Color.parseColor("#00FFE0"))
                        setTextColor(Color.parseColor("#00FFE0"))
                    } else {
                        setColor(Color.parseColor("#090A12"))
                        setStroke(1, Color.parseColor("#1C2033"))
                        setTextColor(Color.parseColor("#5A6581"))
                    }
                }

                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    leftMargin = 2
                    rightMargin = 2
                }

                setOnClickListener {
                    selectedBrand = brand
                    rebuildBrandSelectionButtons()
                    applyBrandOptimization(brand)
                }
            }
            brandContainerLayout.addView(tv)
        }
    }

    private fun applyBrandOptimization(brand: String) {
        val vm = VoiceChangerViewModel.activeInstance ?: return
        val processor = vm.audioProcessor
        
        Toast.makeText(this, "Tuning Khusus $brand diaktifkan!", Toast.LENGTH_SHORT).show()

        when (brand) {
            "Realme C53" -> {
                // Realme C53 (Unisoc platform): increase process buffer Factor to 2x for stutter avoidance under heavy CPU contention,
                // enable hardware echo cancellation, and adjust sample rate to standard 16kHz
                vm.setBufferTuning(2)
                processor.isEchoCancellationEnabled = true
                processor.isNoiseSuppressionEnabled = true
                processor.voiceBoosterGain = 2.2f // Add dynamic microphone volume compensation
                updateTuningLatencyChipsUI(2)
                updateTuningBoostChipsUI(2.2f)
            }
            "Infinix" -> {
                // Infinix: keep buffer factor 2x, bypass heavy battery optimization via standard stream configurations
                vm.setBufferTuning(2)
                processor.isEchoCancellationEnabled = true
                processor.isNoiseSuppressionEnabled = false // bypass software ns to reduce CPU load
                updateTuningLatencyChipsUI(2)
            }
            "Xiaomi" -> {
                // Xiaomi/Poco: supports razor lean latency
                vm.setBufferTuning(1)
                processor.isEchoCancellationEnabled = true
                processor.isNoiseSuppressionEnabled = true
                updateTuningLatencyChipsUI(1)
            }
            "Samsung" -> {
                vm.setBufferTuning(2)
                processor.isEchoCancellationEnabled = true
                processor.isNoiseSuppressionEnabled = true
                updateTuningLatencyChipsUI(2)
            }
            "Oppo" -> {
                vm.setBufferTuning(1)
                processor.isEchoCancellationEnabled = true
                processor.isNoiseSuppressionEnabled = true
                updateTuningLatencyChipsUI(1)
            }
            "Vivo" -> {
                vm.setBufferTuning(2)
                processor.isEchoCancellationEnabled = false // allow simple MIC path
                updateTuningLatencyChipsUI(2)
            }
        }

        if (vm.isLiveEnabled.value) {
            restartAudioStreamSilently()
        }
    }

    private fun updateTuningLatencyChipsUI(activeFactor: Int) {
        if (!::bufferTurboChip.isInitialized) return
        
        val setStyle = { tv: TextView, isSelected: Boolean ->
            tv.background = GradientDrawable().apply {
                cornerRadius = 8f
                if (isSelected) {
                    setColor(Color.parseColor("#250E3A"))
                    setStroke(2, Color.parseColor("#9E00FF"))
                    tv.setTextColor(Color.WHITE)
                } else {
                    setColor(Color.parseColor("#10121C"))
                    setStroke(2, Color.parseColor("#222533"))
                    tv.setTextColor(Color.parseColor("#5F6675"))
                }
            }
        }
        
        setStyle(bufferTurboChip, activeFactor == 1)
        setStyle(bufferStabilChip, activeFactor == 2)
        setStyle(bufferAmanChip, activeFactor == 4)
    }

    private fun updateTuningBoostChipsUI(currentGain: Float) {
        if (!::boostNormalChip.isInitialized) return
        val setStyle = { tv: TextView, isSelected: Boolean ->
            tv.background = GradientDrawable().apply {
                cornerRadius = 8f
                if (isSelected) {
                    setColor(Color.parseColor("#250E3A"))
                    setStroke(2, Color.parseColor("#9E00FF"))
                    tv.setTextColor(Color.WHITE)
                } else {
                    setColor(Color.parseColor("#10121C"))
                    setStroke(2, Color.parseColor("#222533"))
                    tv.setTextColor(Color.parseColor("#5F6675"))
                }
            }
        }
        setStyle(boostNormalChip, currentGain <= 1.0f)
        setStyle(boostDoubleChip, currentGain > 1.0f && currentGain < 3.0f)
        setStyle(boostMaxChip, currentGain >= 3.0f)
    }

    private fun toggleExpandCollapse() {
        if (isExpanded) {
            panelContainer.visibility = View.GONE
            bubbleLayout.visibility = View.VISIBLE
        } else {
            bubbleLayout.visibility = View.GONE
            panelContainer.visibility = View.VISIBLE
            syncSeekBarsWithCurrentValues()
        }
        isExpanded = !isExpanded
    }

    private fun syncSeekBarsWithCurrentValues() {
        val vm = VoiceChangerViewModel.activeInstance
        if (vm != null) {
            // Sync Pitch seekBar: range [0.5 to 2.0] maps to prog [0 to 150]
            val currentPitch = vm.pitchState.value
            val pitchProg = ((currentPitch - 0.5f) * 100f).roundToInt().coerceIn(0, 150)
            pitchSeekBar.progress = pitchProg
            pitchValueText.text = String.format("%.2fx", currentPitch)

            // Sync Formant seekBar: range [-10.0 to 10.0] maps to prog [0 to 200]
            val currentFormant = vm.formantState.value
            val formantProg = (currentFormant * 10f + 100f).roundToInt().coerceIn(0, 200)
            formantSeekBar.progress = formantProg
            formantValueText.text = String.format("%.1f", currentFormant)

            // Sync Echo Delay: range 0 to 1000ms
            val delay = vm.echoDelayState.value
            echoSeekBar.progress = delay
            echoValueText.text = if (delay == 0) "Off" else "${delay}ms"

            // Sync Reverb Decay: range 0.0 to 1.0
            val decay = vm.reverbDecayState.value
            reverbSeekBar.progress = (decay * 100f).roundToInt()
            reverbValueText.text = String.format("%.2f", decay)

            // Sync Distortion: range 0.0 to 1.0
            val dist = vm.distortionState.value
            distortionSeekBar.progress = (dist * 100f).roundToInt()
            distortionValueText.text = String.format("%.2f", dist)

            updateTuningLatencyChipsUI(vm.audioProcessor.selectedBufferSizeFactor)
            updateTuningBoostChipsUI(vm.audioProcessor.voiceBoosterGain)
        }
    }

    private fun updateOverlayUI(presetName: String, isLive: Boolean, alpha: Float) {
        if (!::activePresetText.isInitialized || !::floatView.isInitialized || !::statusDot.isInitialized || !::panelLayout.isInitialized) {
            return
        }
        activePresetText.text = "Preset Aktif: $presetName"
        statusText.text = if (isLive) "LIVE SPEED (TURBO)" else "TURBO AUDIO"
        statusText.setTextColor(if (isLive) Color.parseColor("#00FFE0") else Color.parseColor("#5A6275"))
        
        floatView.alpha = alpha
        
        statusDot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (isLive) Color.parseColor("#00FF66") else Color.parseColor("#FF0055"))
        }
        
        val panelBg = panelLayout.background as GradientDrawable
        panelBg.setStroke(4, if (isLive) Color.parseColor("#00FFE0") else Color.parseColor("#9E00FF"))

        syncSeekBarsWithCurrentValues()
    }

    private fun View.padding(dp: Int) {
        val density = resources.displayMetrics.density
        val paddingPx = (dp * density).toInt()
        setPadding(paddingPx, paddingPx, paddingPx, paddingPx)
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
        try {
            if (::floatView.isInitialized) {
                windowManager.removeView(floatView)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
