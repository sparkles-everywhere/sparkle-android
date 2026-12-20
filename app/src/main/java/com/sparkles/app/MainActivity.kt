package com.yeosangist.sparkles

import android.content.BroadcastReceiver
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.ColorDrawable
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.widget.Button
import android.widget.EditText
import android.widget.ScrollView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowInsetsControllerCompat
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.switchmaterial.SwitchMaterial

class MainActivity : AppCompatActivity() {
    private lateinit var toolbar: MaterialToolbar
    private lateinit var scrollView: ScrollView
    private lateinit var permissionButton: Button
    private lateinit var sparkleSwitch: SwitchMaterial
    private lateinit var applyButton: Button
    private lateinit var sparkleCountInput: EditText
    private lateinit var minSizeInput: EditText
    private lateinit var maxSizeInput: EditText
    private lateinit var minLifetimeInput: EditText
    private lateinit var maxLifetimeInput: EditText
    private lateinit var wiggleDistanceInput: EditText
    private lateinit var maxRotationInput: EditText
    private lateinit var fadeInInput: EditText
    private lateinit var fadeOutInput: EditText
    private lateinit var colorSelectorButton: Button
    private lateinit var colorSelectorContainer: android.widget.LinearLayout
    private lateinit var colorPresetList: android.widget.LinearLayout
    private var isServiceRunning = false
    private var ignoreSwitchChange = false
    private var isLightTheme = false

    private val serviceStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != SparkleService.ACTION_SERVICE_STOPPED) return
            isServiceRunning = false
            saveServiceState(false)
            ignoreSwitchChange = true
            sparkleSwitch.isChecked = false
            ignoreSwitchChange = false
        }
    }

    companion object {
        private const val OVERLAY_PERMISSION_REQUEST_CODE = 1
        private const val PREFS_NAME = "SparklePrefs"
        private const val KEY_SERVICE_RUNNING = "service_running"
        private const val KEY_THEME_LIGHT = "theme_light"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        isLightTheme = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_THEME_LIGHT, false)
        if (isLightTheme) {
            setTheme(R.style.Theme_Sparkles_Light)
        }
        setContentView(R.layout.activity_main)
        bindUi(loadFromPrefs = true)
        registerServiceStateReceiver()
    }

    private fun bindUi(loadFromPrefs: Boolean) {
        toolbar = findViewById(R.id.toolbar)
        scrollView = findViewById(R.id.mainScrollView)
        permissionButton = findViewById(R.id.permissionButton)
        sparkleSwitch = findViewById(R.id.sparkleSwitch)
        applyButton = findViewById(R.id.applyButton)
        sparkleCountInput = findViewById(R.id.sparkleCountInput)
        minSizeInput = findViewById(R.id.minSizeInput)
        maxSizeInput = findViewById(R.id.maxSizeInput)
        minLifetimeInput = findViewById(R.id.minLifetimeInput)
        maxLifetimeInput = findViewById(R.id.maxLifetimeInput)
        wiggleDistanceInput = findViewById(R.id.wiggleDistanceInput)
        maxRotationInput = findViewById(R.id.maxRotationInput)
        fadeInInput = findViewById(R.id.fadeInInput)
        fadeOutInput = findViewById(R.id.fadeOutInput)
        colorSelectorButton = findViewById(R.id.colorSelectorButton)
        colorSelectorContainer = findViewById(R.id.colorSelectorContainer)
        colorPresetList = findViewById(R.id.colorPresetList)

        setupPermissionButton()
        setupSparkleSwitch()
        setupSwitchTint()
        setupApplyButton()
        setupColorSelector()
        setupToolbarMenu()
        setupWindowChrome()

        if (loadFromPrefs) {
            loadSavedParameters()
            checkServiceState()
        } else {
            updateColorSelectorButton()
        }
        checkPermissionStatus()
    }

    override fun onResume() {
        super.onResume()
        checkPermissionStatus()
        checkServiceState()
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(serviceStateReceiver)
        } catch (e: IllegalArgumentException) {
            // Receiver not registered
        }
        super.onDestroy()
    }

    private fun setupToolbarMenu() {
        toolbar.inflateMenu(R.menu.main_menu)
        val toggleItem = toolbar.menu.findItem(R.id.action_theme_toggle)
        if (isLightTheme) {
            toggleItem.icon = ContextCompat.getDrawable(this, R.drawable.ic_dark_mode)
            toggleItem.title = "Switch to black theme"
        } else {
            toggleItem.icon = ContextCompat.getDrawable(this, R.drawable.ic_light_mode)
            toggleItem.title = "Switch to light theme"
        }
        toolbar.setOnMenuItemClickListener { item ->
            if (item.itemId == R.id.action_theme_toggle) {
                toggleTheme()
                true
            } else {
                false
            }
        }
    }

    private fun toggleTheme() {
        val texts = numericInputs().map { it.text.toString() }
        val wasChecked = sparkleSwitch.isChecked
        val scrollY = scrollView.scrollY
        val popupVisible =
            colorSelectorContainer.visibility == android.view.View.VISIBLE

        isLightTheme = !isLightTheme
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_THEME_LIGHT, isLightTheme).apply()

        setTheme(
            if (isLightTheme) R.style.Theme_Sparkles_Light else R.style.Theme_Sparkles
        )
        val themedContext = ContextThemeWrapper(
            this,
            if (isLightTheme) R.style.Theme_Sparkles_Light else R.style.Theme_Sparkles
        )
        val inflated = LayoutInflater.from(this)
            .cloneInContext(themedContext)
            .inflate(R.layout.activity_main, null)
        setContentView(inflated)
        bindUi(loadFromPrefs = false)

        numericInputs().forEachIndexed { index, input ->
            input.setText(texts[index])
        }
        ignoreSwitchChange = true
        sparkleSwitch.isChecked = wasChecked
        ignoreSwitchChange = false
        if (popupVisible) {
            colorSelectorContainer.visibility = android.view.View.VISIBLE
            populateColorPresets()
        }
        scrollView.post { scrollView.scrollTo(0, scrollY) }
    }

    private fun numericInputs(): List<EditText> = listOf(
        sparkleCountInput, minSizeInput, maxSizeInput, minLifetimeInput,
        maxLifetimeInput, wiggleDistanceInput, maxRotationInput, fadeInInput,
        fadeOutInput
    )

    private fun setupWindowChrome() {
        val surface = ContextCompat.getColor(
            this,
            if (isLightTheme) android.R.color.white else android.R.color.black
        )
        window.setBackgroundDrawable(ColorDrawable(surface))
        window.statusBarColor = surface
        window.navigationBarColor = surface
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = isLightTheme
            isAppearanceLightNavigationBars = isLightTheme
        }
    }

    private fun setupSwitchTint() {
        val trackUnchecked = ContextCompat.getColor(
            this,
            if (isLightTheme) R.color.sparkle_switch_track_unchecked_light
            else R.color.sparkle_switch_track_unchecked_dark
        )
        val thumbUnchecked = ContextCompat.getColor(
            this,
            if (isLightTheme) R.color.sparkle_switch_thumb_unchecked_light
            else R.color.sparkle_switch_thumb_unchecked_dark
        )
        val onSurface = ContextCompat.getColor(
            this,
            if (isLightTheme) android.R.color.black else android.R.color.white
        )
        val surface = ContextCompat.getColor(
            this,
            if (isLightTheme) android.R.color.white else android.R.color.black
        )

        sparkleSwitch.trackTintList = ColorStateList(
            arrayOf(
                intArrayOf(-android.R.attr.state_enabled, android.R.attr.state_checked),
                intArrayOf(-android.R.attr.state_enabled, -android.R.attr.state_checked),
                intArrayOf(android.R.attr.state_checked),
                intArrayOf()
            ),
            intArrayOf(
                ColorUtils.setAlphaComponent(onSurface, (0.12f * 255).toInt()),
                ColorUtils.setAlphaComponent(trackUnchecked, (0.12f * 255).toInt()),
                accentCheckedTrackColor(),
                trackUnchecked
            )
        )

        sparkleSwitch.thumbTintList = ColorStateList(
            arrayOf(
                intArrayOf(-android.R.attr.state_enabled, -android.R.attr.state_checked),
                intArrayOf(-android.R.attr.state_enabled, android.R.attr.state_checked),
                intArrayOf(android.R.attr.state_checked),
                intArrayOf()
            ),
            intArrayOf(
                ColorUtils.setAlphaComponent(onSurface, (0.38f * 255).toInt()),
                ColorUtils.setAlphaComponent(surface, (0.38f * 255).toInt()),
                accentCheckedThumbColor(),
                thumbUnchecked
            )
        )
    }

    private fun accentCheckedTrackColor(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.getColor(
                this,
                if (isLightTheme) android.R.color.system_accent1_600
                else android.R.color.system_accent1_300
            )
        } else {
            ContextCompat.getColor(
                this,
                if (isLightTheme) android.R.color.holo_blue_dark
                else android.R.color.holo_blue_light
            )
        }
    }

    private fun accentCheckedThumbColor(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !isLightTheme) {
            ContextCompat.getColor(this, android.R.color.system_accent1_800)
        } else {
            ContextCompat.getColor(this, android.R.color.white)
        }
    }

    private fun setupPermissionButton() {
        permissionButton.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                startActivityForResult(intent, OVERLAY_PERMISSION_REQUEST_CODE)
            }
        }
    }

    private fun setupSparkleSwitch() {
        sparkleSwitch.setOnCheckedChangeListener { _, isChecked ->
            if (ignoreSwitchChange) return@setOnCheckedChangeListener
            if (isChecked) {
                if (hasOverlayPermission()) {
                    startSparkleService()
                } else {
                    sparkleSwitch.isChecked = false
                    Toast.makeText(
                        this,
                        "Please grant overlay permission first",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } else {
                stopSparkleService()
            }
        }
    }

    private fun checkPermissionStatus() {
        val hasPermission = hasOverlayPermission()
        if (hasPermission) {
            permissionButton.text = "Manage permission"
            permissionButton.isEnabled = true
            sparkleSwitch.isEnabled = true
        } else {
            permissionButton.text = "Grant permission"
            permissionButton.isEnabled = true
            sparkleSwitch.isEnabled = false
            if (sparkleSwitch.isChecked) {
                sparkleSwitch.isChecked = false
            }
        }
    }

    private fun hasOverlayPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(this)
        } else {
            true
        }
    }

    private fun startSparkleService() {
        SparkleService.startService(this)
        isServiceRunning = true
        saveServiceState(true)
    }

    private fun stopSparkleService() {
        SparkleService.stopService(this)
        isServiceRunning = false
        saveServiceState(false)
    }

    private fun setupApplyButton() {
        applyButton.setOnClickListener {
        applyParameters()
        }
    }

    private fun applyParameters() {
        try {
            SparkleConfig.sparkleCount = sparkleCountInput.text.toString().toInt()
            SparkleConfig.minSize = minSizeInput.text.toString().toFloat()
            SparkleConfig.maxSize = maxSizeInput.text.toString().toFloat()
            SparkleConfig.minLifetime = minLifetimeInput.text.toString().toLong()
            SparkleConfig.maxLifetime = maxLifetimeInput.text.toString().toLong()
            SparkleConfig.wiggleDistance = wiggleDistanceInput.text.toString().toFloat()
            SparkleConfig.maxRotation = maxRotationInput.text.toString().toFloat()
            SparkleConfig.fadeInDuration = fadeInInput.text.toString().toLong()
            SparkleConfig.fadeOutDuration = fadeOutInput.text.toString().toLong()

            saveParameters()

            if (isServiceRunning) {
                stopSparkleService()
                startSparkleService()
            }

            Toast.makeText(this, "Parameters applied", Toast.LENGTH_SHORT).show()
        } catch (e: NumberFormatException) {
            Toast.makeText(this, "Invalid input values", Toast.LENGTH_SHORT).show()
        }
    }

    private fun setupColorSelector() {
        colorSelectorButton.setOnClickListener {
            val isVisible = colorSelectorContainer.visibility == android.view.View.VISIBLE
            colorSelectorContainer.visibility = if (isVisible) android.view.View.GONE else android.view.View.VISIBLE
            if (!isVisible) {
                populateColorPresets()
            }
        }
    }

    private fun populateColorPresets() {
        colorPresetList.removeAllViews()
        
        for (preset in ColorPreset.DEFAULT_PRESETS) {
            val presetView = createColorPresetView(preset)
            colorPresetList.addView(presetView)
        }
    }

    private fun createColorPresetView(preset: ColorPreset): android.view.View {
        val context = this
        val displayMetrics = context.resources.displayMetrics
        val screenWidth = displayMetrics.widthPixels
        val containerWidth = (screenWidth * 0.5).toInt()
        
        val layoutParams = android.widget.LinearLayout.LayoutParams(
            containerWidth,
            android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
        )
        layoutParams.setMargins(0, 0, 0, 8)
        
        val container = android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            setLayoutParams(layoutParams)
            setPadding(8, 8, 8, 8)
        }
        container.gravity = android.view.Gravity.CENTER
        
        val colorPreview = android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
        }
        
        val height = (48 * displayMetrics.density).toInt()
        colorPreview.layoutParams = android.widget.LinearLayout.LayoutParams(
            android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
            height
        )
        
        if (preset.isRainbow) {
            // Show horizontal stripes for rainbow/flag presets, sized to match
            // the single-colour previews (120dp-wide) by sharing the width equally.
            val totalWidth = (120 * displayMetrics.density).toInt()
            colorPreview.layoutParams = android.widget.LinearLayout.LayoutParams(
                totalWidth,
                height
            )
            for (color in preset.rainbowColors) {
                val stripe = android.view.View(context)
                stripe.layoutParams = android.widget.LinearLayout.LayoutParams(
                    0,
                    height,
                    1f
                )
                stripe.setBackgroundColor(color)
                colorPreview.addView(stripe)
            }
        } else if (preset.useTextDisplay) {
            val labelBackground = when (preset.name) {
                "Black" -> android.graphics.Color.WHITE
                "White" -> android.graphics.Color.BLACK
                else -> preset.color
            }
            val labelColor = when (preset.name) {
                "Black", "Orange", "Yellow", "Green" -> android.graphics.Color.BLACK
                "White", "Red", "Blue", "Purple", "Pink" -> android.graphics.Color.WHITE
                else -> android.graphics.Color.DKGRAY
            }
            colorPreview.layoutParams = android.widget.LinearLayout.LayoutParams(
                (120 * displayMetrics.density).toInt(),
                height
            )
            colorPreview.setBackgroundColor(labelBackground)
            colorPreview.gravity = android.view.Gravity.CENTER
            
            val label = android.widget.TextView(context)
            label.layoutParams = android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
            )
            label.text = preset.name
            label.textSize = 20f
            label.setTextColor(labelColor)
            colorPreview.addView(label)
        } else {
            // Single color block
            colorPreview.layoutParams = android.widget.LinearLayout.LayoutParams(48, 48)
            colorPreview.setBackgroundColor(preset.color)
        }
        
        container.addView(colorPreview)
        
        container.setOnClickListener {
            SparkleConfig.selectedColorPreset = preset
            updateColorSelectorButton()
            colorSelectorContainer.visibility = android.view.View.GONE
            saveParameters()
            
            if (isServiceRunning) {
                stopSparkleService()
                startSparkleService()
            }
        }
        
        return container
    }

    private fun updateColorSelectorButton() {
        val preset = SparkleConfig.selectedColorPreset

        colorSelectorButton.backgroundTintList = null
        colorSelectorButton.backgroundTintMode = null
        
        if (preset.isRainbow) {
            // Show color preview for rainbow/flag presets
            val height = 48
            val stripeWidth = 12
            val totalWidth = preset.rainbowColors.size * stripeWidth
            
            val bitmap = android.graphics.Bitmap.createBitmap(totalWidth, height, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bitmap)
            val paint = android.graphics.Paint()
            
            for (i in preset.rainbowColors.indices) {
                paint.color = preset.rainbowColors[i]
                canvas.drawRect((i * stripeWidth).toFloat(), 0f, ((i + 1) * stripeWidth).toFloat(), height.toFloat(), paint)
            }
            
            val drawable = android.graphics.drawable.BitmapDrawable(resources, bitmap)
            colorSelectorButton.background = drawable
            colorSelectorButton.text = ""
        } else if (preset.useTextDisplay) {
            colorSelectorButton.background = null
            colorSelectorButton.setBackgroundColor(
                when (preset.name) {
                    "Black" -> android.graphics.Color.WHITE
                    "White" -> android.graphics.Color.BLACK
                    else -> preset.color
                }
            )
            colorSelectorButton.setTextColor(
                when (preset.name) {
                    "Black", "Orange", "Yellow", "Green" -> android.graphics.Color.BLACK
                    "White", "Red", "Blue", "Purple", "Pink" -> android.graphics.Color.WHITE
                    else -> android.graphics.Color.DKGRAY
                }
            )
            colorSelectorButton.text = preset.name
        } else {
            // Show single color block
            colorSelectorButton.background = null
            colorSelectorButton.setBackgroundColor(preset.color)
            colorSelectorButton.text = ""
        }
    }

    private fun saveParameters() {
        SparkleConfig.save(this)
    }

    private fun loadSavedParameters() {
        SparkleConfig.load(this)
        sparkleCountInput.setText(SparkleConfig.sparkleCount.toString())
        minSizeInput.setText(SparkleConfig.minSize.toString())
        maxSizeInput.setText(SparkleConfig.maxSize.toString())
        minLifetimeInput.setText(SparkleConfig.minLifetime.toString())
        maxLifetimeInput.setText(SparkleConfig.maxLifetime.toString())
        wiggleDistanceInput.setText(SparkleConfig.wiggleDistance.toString())
        maxRotationInput.setText(SparkleConfig.maxRotation.toString())
        fadeInInput.setText(SparkleConfig.fadeInDuration.toString())
        fadeOutInput.setText(SparkleConfig.fadeOutDuration.toString())
        updateColorSelectorButton()
    }

    private fun registerServiceStateReceiver() {
        val filter = IntentFilter(SparkleService.ACTION_SERVICE_STOPPED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(serviceStateReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(serviceStateReceiver, filter)
        }
    }

    private fun saveServiceState(isRunning: Boolean) {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_SERVICE_RUNNING, isRunning).apply()
    }

    private fun checkServiceState() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val wasRunning = prefs.getBoolean(KEY_SERVICE_RUNNING, false)
        
        if (wasRunning && hasOverlayPermission()) {
            sparkleSwitch.isChecked = true
            isServiceRunning = true
        } else {
            sparkleSwitch.isChecked = false
            isServiceRunning = false
            saveServiceState(false)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == OVERLAY_PERMISSION_REQUEST_CODE) {
            checkPermissionStatus()
        }
    }
}
