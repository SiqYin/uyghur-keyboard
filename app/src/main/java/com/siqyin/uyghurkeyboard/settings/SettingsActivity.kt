package com.siqyin.uyghurkeyboard.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.ArrayAdapter
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.TextView
import androidx.appcompat.R as AppCompatR
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import androidx.core.os.ConfigurationCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.NestedScrollView
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import com.google.android.material.R as MaterialR
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.snackbar.Snackbar
import com.siqyin.uyghurkeyboard.R
import com.siqyin.uyghurkeyboard.ui.AnarColorTokens
import com.siqyin.uyghurkeyboard.ui.AppTheme
import com.siqyin.uyghurkeyboard.ui.ContinuousSegmentSlider
import com.siqyin.uyghurkeyboard.ui.FontOption
import com.siqyin.uyghurkeyboard.ui.Fonts
import com.siqyin.uyghurkeyboard.ui.PillSegmentedToggle
import com.siqyin.uyghurkeyboard.ui.attachSpringPressEffect
import com.siqyin.uyghurkeyboard.update.UpdateChecker
import com.siqyin.uyghurkeyboard.update.UpdateNotifier
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/**
 * Material You settings interface inspired by Fcitx5 Android & modern M3 system preferences.
 * Every control persists directly to SettingsStore and applies to the IME in real time.
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var store: SettingsStore
    private lateinit var rootScroll: NestedScrollView
    private lateinit var mainContainer: LinearLayout

    // Status card views updated on onResume
    private lateinit var statusBadge: TextView
    private lateinit var statusIcon: ImageView
    private lateinit var statusHint: TextView
    private lateinit var btnSwitchIme: MaterialButton

    // Stateful controls synced on Reset to Defaults
    private lateinit var layoutToggle: PillSegmentedToggle
    private lateinit var themeToggle: PillSegmentedToggle
    private lateinit var heightSlider: ContinuousSegmentSlider
    private lateinit var fontNameView: TextView
    private lateinit var fontPreviewView: TextView

    private val switchSyncCallbacks = mutableListOf<() -> Unit>()
    private var suppressSwitchCallbacks = false

    private val updateExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingUpdateResult: UpdateChecker.Result? = null
    private var updateDialog: AlertDialog? = null
    private var notificationPermissionDialog: AlertDialog? = null
    private var lastUpdateActionAtMs = 0L
    private var manualCheckInProgress = false

    override fun onCreate(savedInstanceState: Bundle?) {
        store = SettingsStore(this)
        AppTheme.apply(store.themeMode)
        if (store.useDynamicColor) {
            DynamicColors.applyToActivityIfAvailable(this)
        }
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (ConfigurationCompat.getLocales(resources.configuration)[0]?.language == "ug") {
            window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        buildUi()
        refreshStatusCard()
        maybeRequestNotificationPermission()
    }

    override fun onStart() {
        super.onStart()
        checkAppUpdateOnOpen()
    }

    override fun onResume() {
        super.onResume()
        refreshStatusCard()
    }

    override fun onDestroy() {
        updateDialog?.dismiss()
        notificationPermissionDialog?.dismiss()
        updateExecutor.shutdownNow()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQ_POST_NOTIFICATIONS) return
        if (grantResults.getOrNull(0) == PackageManager.PERMISSION_GRANTED) {
            pendingUpdateResult?.let { pushUpdateNotificationIfNeeded(it) }
        }
        maybeShowPendingUpdateDialog(force = false)
    }

    private fun buildUi() {
        val surfaceBg = MaterialColors.getColor(
            this,
            android.R.attr.colorBackground,
            AnarColorTokens.resolveSurfaceContainerLow(this)
        )

        rootScroll = NestedScrollView(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(surfaceBg)
            isFillViewport = true
            clipToPadding = false
        }

        mainContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setPadding(dp(16), dp(12), dp(16), dp(36))
        }

        ViewCompat.setOnApplyWindowInsetsListener(rootScroll) { _, insets ->
            val sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            mainContainer.setPadding(
                dp(16) + sysBars.left,
                dp(16) + sysBars.top,
                dp(16) + sysBars.right,
                dp(36) + sysBars.bottom
            )
            insets
        }

        mainContainer.addView(buildHeroHeader())
        mainContainer.addView(buildStatusCard())

        // Section: Default Script
        mainContainer.addView(makeSectionHeader(R.string.settings_section_default_layout))
        mainContainer.addView(buildDefaultLayoutCard())

        // Section: Appearance & Layout
        mainContainer.addView(makeSectionHeader(R.string.settings_section_appearance))
        mainContainer.addView(buildAppearanceCard())

        // Section: Input & Smart Assist
        mainContainer.addView(makeSectionHeader(R.string.settings_section_input))
        mainContainer.addView(buildInputCard())

        // Section: Haptics & Audio
        mainContainer.addView(makeSectionHeader(R.string.settings_section_feedback))
        mainContainer.addView(buildFeedbackCard())

        // Section: Anar Ecosystem (companion app linkage)
        mainContainer.addView(makeSectionHeader(R.string.settings_section_ecosystem))
        mainContainer.addView(buildEcosystemCard())

        // Section: Updates
        mainContainer.addView(makeSectionHeader(R.string.settings_section_updates))
        mainContainer.addView(buildUpdatesCard())

        // Section: Data & Reset
        mainContainer.addView(makeSectionHeader(R.string.settings_section_data))
        mainContainer.addView(buildDataCard())

        // Footer hint
        val footer = TextView(this).apply {
            text = getString(R.string.settings_footer_realtime)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(AnarColorTokens.resolveOnSurfaceVariant(context))
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(18), dp(12), dp(8))
        }
        mainContainer.addView(footer)

        // Subtle staggered Material You entrance animation across cards
        val interpolator = FastOutSlowInInterpolator()
        for (i in 0 until mainContainer.childCount) {
            val child = mainContainer.getChildAt(i)
            child.alpha = 0f
            child.translationY = dp(16).toFloat()
            child.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay((i * 28L).coerceAtMost(280L))
                .setDuration(260L)
                .setInterpolator(interpolator)
                .start()
        }

        rootScroll.addView(mainContainer)
        setContentView(rootScroll)
    }

    private fun buildHeroHeader(): View {
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(8), dp(4), dp(14))
        }

        val icon = ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher_round)
            val sz = dp(56)
            layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
                marginEnd = dp(14)
            }
            attachSpringPressEffect(0.92f)
        }
        header.addView(icon)

        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val titleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val title = TextView(this).apply {
            text = getString(R.string.settings_title)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(AnarColorTokens.resolveOnSurface(context))
        }
        titleRow.addView(title)

        val versionName = runCatching {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "2.0.0"
        }.getOrDefault("2.0.0")

        val versionPill = TextView(this).apply {
            text = "v$versionName"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(AnarColorTokens.resolveOnPrimaryContainer(context))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat()
                setColor(AnarColorTokens.resolvePrimaryContainer(context))
            }
            setPadding(dp(9), dp(3), dp(9), dp(3))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(10)
            }
        }
        titleRow.addView(versionPill)
        textCol.addView(titleRow)

        val subtitle = TextView(this).apply {
            text = getString(R.string.app_subtitle)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setTextColor(AnarColorTokens.resolveOnSurfaceVariant(context))
            setPadding(0, dp(2), 0, 0)
        }
        textCol.addView(subtitle)

        header.addView(textCol)
        return header
    }

    private fun buildStatusCard(): MaterialCardView {
        val (card, body) = makeCard(topMarginDp = 4, bottomMarginDp = 6)

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(8))
        }

        statusIcon = ImageView(this).apply {
            val sz = dp(22)
            layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
                marginEnd = dp(10)
            }
        }
        topRow.addView(statusIcon)

        val titleView = TextView(this).apply {
            text = getString(R.string.settings_setup_card_title)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(AnarColorTokens.resolveOnSurface(context))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        topRow.addView(titleView)

        statusBadge = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(10), dp(4), dp(10), dp(4))
        }
        topRow.addView(statusBadge)
        body.addView(topRow)

        statusHint = TextView(this).apply {
            text = getString(R.string.settings_enable_hint)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(AnarColorTokens.resolveOnSurfaceVariant(context))
            setPadding(dp(16), 0, dp(16), dp(12))
        }
        body.addView(statusHint)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(16), 0, dp(16), dp(16))
        }

        val btnEnable = MaterialButton(
            this,
            null,
            MaterialR.attr.materialButtonOutlinedStyle
        ).apply {
            text = getString(R.string.settings_open_ime_settings)
            isAllCaps = false
            cornerRadius = dp(999)
            attachSpringPressEffect()
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
            }
        }
        btnRow.addView(btnEnable)

        btnSwitchIme = MaterialButton(this).apply {
            text = getString(R.string.settings_switch_ime)
            isAllCaps = false
            cornerRadius = dp(999)
            attachSpringPressEffect()
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(8)
            }
            setOnClickListener {
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showInputMethodPicker()
            }
        }
        btnRow.addView(btnSwitchIme)
        body.addView(btnRow)

        return card
    }

    private fun refreshStatusCard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        val pkg = packageName
        val enabled = imm.enabledInputMethodList.any { it.packageName == pkg }
        val defaultIme = runCatching {
            Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        }.getOrNull().orEmpty()
        val active = defaultIme.startsWith("$pkg/")

        when {
            active -> {
                statusBadge.text = getString(R.string.settings_status_ready)
                statusBadge.setTextColor(AnarColorTokens.resolveOnPrimaryContainer(this))
                statusBadge.background = pillBg(AnarColorTokens.resolvePrimaryContainer(this))
                statusIcon.setImageResource(R.drawable.ic_baseline_check_circle_24)
                statusIcon.imageTintList = ColorStateList.valueOf(AnarColorTokens.resolvePrimary(this))
                statusHint.visibility = View.GONE
            }
            enabled -> {
                statusBadge.text = getString(R.string.settings_status_enabled_not_default)
                val tertiaryCont = MaterialColors.getColor(
                    this,
                    MaterialR.attr.colorTertiaryContainer,
                    AnarColorTokens.resolvePrimaryContainer(this)
                )
                val onTertiaryCont = MaterialColors.getColor(
                    this,
                    MaterialR.attr.colorOnTertiaryContainer,
                    AnarColorTokens.resolveOnPrimaryContainer(this)
                )
                statusBadge.setTextColor(onTertiaryCont)
                statusBadge.background = pillBg(tertiaryCont)
                statusIcon.setImageResource(R.drawable.ic_baseline_keyboard_24)
                statusIcon.imageTintList = ColorStateList.valueOf(onTertiaryCont)
                statusHint.visibility = View.VISIBLE
            }
            else -> {
                statusBadge.text = getString(R.string.settings_status_disabled)
                val errorCont = MaterialColors.getColor(
                    this,
                    MaterialR.attr.colorErrorContainer,
                    AnarColorTokens.resolveSurfaceContainerHigh(this)
                )
                val onErrorCont = MaterialColors.getColor(
                    this,
                    MaterialR.attr.colorOnErrorContainer,
                    AnarColorTokens.resolveOnSurface(this)
                )
                statusBadge.setTextColor(onErrorCont)
                statusBadge.background = pillBg(errorCont)
                statusIcon.setImageResource(R.drawable.ic_baseline_keyboard_24)
                statusIcon.imageTintList = ColorStateList.valueOf(onErrorCont)
                statusHint.visibility = View.VISIBLE
            }
        }
        btnSwitchIme.isEnabled = enabled
    }

    private fun buildDefaultLayoutCard(): MaterialCardView {
        val (card, body) = makeCard()

        val padBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }

        layoutToggle = PillSegmentedToggle(this).apply {
            val idx = if (store.defaultLayout == "uly") 1 else 0
            setOptions(
                getString(R.string.settings_layout_uey),
                getString(R.string.settings_layout_uly),
                idx,
                animate = false
            )
            onSelectionChanged = { chosen ->
                store.defaultLayout = if (chosen == 1) "uly" else "uey"
            }
        }
        padBox.addView(
            layoutToggle,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        val footer = TextView(this).apply {
            text = getString(R.string.settings_layout_footer)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(AnarColorTokens.resolveOnSurfaceVariant(context))
            setPadding(dp(4), dp(10), dp(4), 0)
        }
        padBox.addView(footer)
        body.addView(padBox)

        return card
    }

    private fun buildAppearanceCard(): MaterialCardView {
        val (card, body) = makeCard()

        // 1. Theme Bouncy Pill Selector (4 options matching Anar Dictionary)
        val themeBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(12))
        }
        themeBox.addView(makeFieldLabel(R.string.settings_theme))
        themeToggle = PillSegmentedToggle(this).apply {
            val labels = listOf(
                getString(R.string.settings_theme_system),
                getString(R.string.settings_theme_light),
                getString(R.string.settings_theme_dark),
                getString(R.string.settings_theme_eyecare)
            )
            val currentIdx = SettingsStore.THEME_MODES.indexOf(store.themeMode).coerceAtLeast(0)
            setOptions(labels, currentIdx, animate = false)
            onSelectionChanged = { idx ->
                val mode = SettingsStore.THEME_MODES[idx]
                if (store.themeMode != mode) {
                    store.themeMode = mode
                    AppTheme.apply(mode)
                }
            }
        }
        themeBox.addView(
            themeToggle,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        body.addView(themeBox)
        body.addView(makeDivider())

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            addSwitchRow(
                body,
                R.string.settings_dynamic_color,
                R.string.settings_dynamic_color_desc,
                getter = { store.useDynamicColor },
                setter = { enabled ->
                    if (store.useDynamicColor != enabled) {
                        store.useDynamicColor = enabled
                        recreate()
                    }
                }
            )
            body.addView(makeDivider())
        }

        // 2. Display Font Picker Row with Live Preview
        val fontRow = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            val outVal = TypedValue()
            context.theme.resolveAttribute(android.R.attr.selectableItemBackground, outVal, true)
            setBackgroundResource(outVal.resourceId)
            isClickable = true
            isFocusable = true
            setOnClickListener { showFontPickerDialog() }
        }
        val fontTopRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val fontLabel = TextView(this).apply {
            text = getString(R.string.settings_font)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            setTextColor(AnarColorTokens.resolveOnSurface(context))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        fontTopRow.addView(fontLabel)
        fontNameView = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(AnarColorTokens.resolvePrimary(context))
        }
        fontTopRow.addView(fontNameView)
        fontRow.addView(fontTopRow)

        fontPreviewView = TextView(this).apply {
            text = getString(R.string.settings_font_preview_sample)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTextColor(AnarColorTokens.resolveOnSurfaceVariant(context))
            setPadding(0, dp(4), 0, 0)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        fontRow.addView(fontPreviewView)
        updateFontPreviewText()
        body.addView(fontRow)
        body.addView(makeDivider())

        // 3. Keyboard Height Continuous Slider (5 invisible backend segments)
        val heightBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(6))
        }
        heightBox.addView(makeFieldLabel(R.string.settings_height))
        heightSlider = ContinuousSegmentSlider(this).apply {
            val labels = listOf(
                getString(R.string.settings_height_compact),
                getString(R.string.settings_height_short),
                getString(R.string.settings_height_standard),
                getString(R.string.settings_height_tall),
                getString(R.string.settings_height_extra_tall)
            )
            setSegments(labels, store.keyboardHeightIndex, animate = false)
            onSegmentChanged = { idx ->
                store.keyboardHeightIndex = idx
            }
        }
        heightBox.addView(
            heightSlider,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        body.addView(heightBox)
        body.addView(makeDivider())

        // 4. Number row & Key popup switches
        addSwitchRow(
            body,
            R.string.settings_number_row,
            R.string.settings_number_row_desc,
            getter = { store.showNumberRow },
            setter = { store.showNumberRow = it }
        )
        body.addView(makeDivider())
        addSwitchRow(
            body,
            R.string.settings_key_popup,
            R.string.settings_key_popup_desc,
            getter = { store.keyPopupPreview },
            setter = { store.keyPopupPreview = it }
        )

        return card
    }

    private fun buildInputCard(): MaterialCardView {
        val (card, body) = makeCard()
        addSwitchRow(
            body,
            R.string.settings_transliterate,
            R.string.settings_transliterate_desc,
            getter = { store.fastUyghur },
            setter = { store.fastUyghur = it }
        )
        body.addView(makeDivider())
        addSwitchRow(
            body,
            R.string.settings_auto_space,
            R.string.settings_auto_space_desc,
            getter = { store.autoSpace },
            setter = { store.autoSpace = it }
        )
        body.addView(makeDivider())
        addSwitchRow(
            body,
            R.string.settings_smart_space_fix,
            R.string.settings_smart_space_fix_desc,
            getter = { store.smartSpaceFix },
            setter = { store.smartSpaceFix = it }
        )
        body.addView(makeDivider())
        addSwitchRow(
            body,
            R.string.settings_double_space_period,
            R.string.settings_double_space_period_desc,
            getter = { store.doubleSpacePeriod },
            setter = { store.doubleSpacePeriod = it }
        )
        body.addView(makeDivider())
        addSwitchRow(
            body,
            R.string.settings_auto_capitalize,
            R.string.settings_auto_capitalize_desc,
            getter = { store.autoCapitalize },
            setter = { store.autoCapitalize = it }
        )
        body.addView(makeDivider())
        addSwitchRow(
            body,
            R.string.settings_auto_correct,
            R.string.settings_auto_correct_desc,
            getter = { store.autoCorrect },
            setter = { store.autoCorrect = it }
        )
        body.addView(makeDivider())
        addSwitchRow(
            body,
            R.string.settings_next_word_prediction,
            R.string.settings_next_word_prediction_desc,
            getter = { store.nextWordPrediction },
            setter = { store.nextWordPrediction = it }
        )
        body.addView(makeDivider())
        addSwitchRow(
            body,
            R.string.settings_remember_words,
            R.string.settings_remember_words_desc,
            getter = { store.rememberWords },
            setter = { store.rememberWords = it }
        )
        return card
    }

    private fun buildFeedbackCard(): MaterialCardView {
        val (card, body) = makeCard()
        addSwitchRow(
            body,
            R.string.settings_vibrate,
            descRes = null,
            getter = { store.vibrate },
            setter = { store.vibrate = it }
        )
        body.addView(makeDivider())
        addSwitchRow(
            body,
            R.string.settings_sound,
            descRes = null,
            getter = { store.sound },
            setter = { store.sound = it }
        )
        return card
    }

    private fun buildEcosystemCard(): MaterialCardView {
        val (card, body) = makeCard()
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }

        val motto = TextView(this).apply {
            text = getString(R.string.ecosystem_motto)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(AnarColorTokens.resolveOnPrimaryContainer(context))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14).toFloat()
                setColor(ColorUtils.setAlphaComponent(AnarColorTokens.resolvePrimaryContainer(context), 185))
            }
            setPadding(dp(12), dp(9), dp(12), dp(9))
        }
        col.addView(motto)

        val dictTitle = TextView(this).apply {
            text = getString(R.string.ecosystem_dict_title)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(AnarColorTokens.resolveOnSurface(context))
            setPadding(0, dp(12), 0, dp(4))
        }
        col.addView(dictTitle)

        val dictDesc = TextView(this).apply {
            text = getString(R.string.ecosystem_dict_desc)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(AnarColorTokens.resolveOnSurfaceVariant(context))
        }
        col.addView(dictDesc)

        val stats = TextView(this).apply {
            text = getString(R.string.ecosystem_lexicon_stats)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(AnarColorTokens.resolveSecondary(context))
            setPadding(0, dp(6), 0, dp(12))
        }
        col.addView(stats)

        val dictInstalled = packageManager.getLaunchIntentForPackage(ANAR_DICT_PACKAGE) != null
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        val btnOpenOrGet = MaterialButton(this).apply {
            text = getString(
                if (dictInstalled) R.string.ecosystem_open_dict else R.string.ecosystem_download_dict
            )
            isAllCaps = false
            cornerRadius = dp(999)
            attachSpringPressEffect()
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f).apply {
                marginEnd = dp(8)
            }
            setOnClickListener {
                val launch = packageManager.getLaunchIntentForPackage(ANAR_DICT_PACKAGE)
                if (launch != null) {
                    runCatching { startActivity(launch) }
                } else {
                    runCatching {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ANAR_DICT_RELEASE_URL)))
                    }
                }
            }
        }
        btnRow.addView(btnOpenOrGet)

        val btnGithub = MaterialButton(
            this,
            null,
            MaterialR.attr.materialButtonOutlinedStyle
        ).apply {
            text = getString(R.string.ecosystem_github)
            isAllCaps = false
            cornerRadius = dp(999)
            attachSpringPressEffect()
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f)
            setOnClickListener {
                runCatching {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ANAR_DICT_REPO_URL)))
                }
            }
        }
        btnRow.addView(btnGithub)
        col.addView(btnRow)
        body.addView(col)
        return card
    }

    private fun buildUpdatesCard(): MaterialCardView {
        val (card, body) = makeCard()
        addSwitchRow(
            body,
            R.string.settings_auto_check_updates,
            R.string.settings_auto_check_updates_desc,
            getter = { store.autoCheckUpdates },
            setter = { store.autoCheckUpdates = it }
        )
        body.addView(makeDivider())
        val btnWrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(14))
        }
        val btnCheckNow = MaterialButton(
            this,
            null,
            MaterialR.attr.materialButtonOutlinedStyle
        ).apply {
            text = getString(R.string.settings_check_updates_now)
            isAllCaps = false
            cornerRadius = dp(999)
            attachSpringPressEffect()
            setOnClickListener { runManualUpdateCheck(this) }
        }
        btnWrap.addView(
            btnCheckNow,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        body.addView(btnWrap)
        return card
    }

    private fun maybeRequestNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (!store.autoCheckUpdates) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            return
        }
        if (store.notificationPermissionPrompted) return
        notificationPermissionDialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.notification_permission_title)
            .setMessage(R.string.notification_permission_message)
            .setNegativeButton(R.string.i_do_not_need_it) { _, _ ->
                store.notificationPermissionPrompted = true
            }
            .setPositiveButton(R.string.grant_permission) { _, _ ->
                store.notificationPermissionPrompted = true
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_POST_NOTIFICATIONS)
            }
            .setOnDismissListener {
                notificationPermissionDialog = null
                maybeShowPendingUpdateDialog(force = false)
            }
            .show()
    }

    private fun checkAppUpdateOnOpen() {
        if (!store.autoCheckUpdates) return
        val appCtx = applicationContext
        runCatching {
            updateExecutor.execute {
                val result = runCatching { UpdateChecker.fetchLatestAvailable(appCtx) }.getOrNull()
                    ?: return@execute
                mainHandler.post {
                    if (isFinishing || isDestroyed) return@post
                    pendingUpdateResult = result
                    pushUpdateNotificationIfNeeded(result)
                    maybeShowPendingUpdateDialog(force = false)
                }
            }
        }
    }

    private fun runManualUpdateCheck(button: MaterialButton) {
        if (manualCheckInProgress) return
        manualCheckInProgress = true
        val originalLabel = getString(R.string.settings_check_updates_now)
        button.isEnabled = false
        button.text = getString(R.string.update_checking)
        val appCtx = applicationContext
        runCatching {
            updateExecutor.execute {
                val outcome = runCatching { UpdateChecker.checkNow(appCtx) }
                    .getOrElse { UpdateChecker.CheckOutcome.Failed }
                mainHandler.post {
                    manualCheckInProgress = false
                    if (isFinishing || isDestroyed) return@post
                    button.isEnabled = true
                    button.text = originalLabel
                    when (outcome) {
                        is UpdateChecker.CheckOutcome.UpdateAvailable -> {
                            pendingUpdateResult = outcome.result
                            pushUpdateNotificationIfNeeded(outcome.result)
                            maybeShowPendingUpdateDialog(force = true)
                        }
                        is UpdateChecker.CheckOutcome.UpToDate -> {
                            Snackbar.make(
                                rootScroll,
                                getString(R.string.update_up_to_date, outcome.currentVersion),
                                Snackbar.LENGTH_SHORT
                            ).show()
                        }
                        UpdateChecker.CheckOutcome.Failed -> {
                            Snackbar.make(
                                rootScroll,
                                R.string.update_check_failed,
                                Snackbar.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            }
        }.onFailure {
            manualCheckInProgress = false
            button.isEnabled = true
            button.text = originalLabel
        }
    }

    private fun pushUpdateNotificationIfNeeded(result: UpdateChecker.Result) {
        val appCtx = applicationContext
        if (!UpdateChecker.shouldNotify(store, result.latestVersion)) return
        if (!UpdateNotifier.canNotify(appCtx)) return
        runCatching {
            UpdateNotifier.show(appCtx, result.latestVersion, result.pageUrl)
            UpdateChecker.markNotified(store, result.latestVersion)
        }
    }

    private fun maybeShowPendingUpdateDialog(force: Boolean) {
        if (isFinishing || isDestroyed) return
        if (updateDialog?.isShowing == true || notificationPermissionDialog?.isShowing == true) return
        if (!force && lastUpdateActionAtMs > 0L && SystemClock.elapsedRealtime() - lastUpdateActionAtMs < 30_000L) {
            return
        }
        val result = pendingUpdateResult ?: return
        if (!force && !UpdateChecker.shouldShowDialog(store, result.latestVersion)) return

        updateDialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.update_dialog_title)
            .setMessage(getString(R.string.update_dialog_message, result.latestVersion))
            .setPositiveButton(R.string.update_action_now) { _, _ ->
                lastUpdateActionAtMs = SystemClock.elapsedRealtime()
                runCatching {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(result.pageUrl)))
                }
            }
            .setNegativeButton(R.string.update_action_later) { _, _ ->
                UpdateChecker.markDismissed(store, result.latestVersion)
                UpdateNotifier.cancel(this)
                pendingUpdateResult = null
            }
            .setOnDismissListener {
                updateDialog = null
            }
            .show()
    }

    private fun buildDataCard(): MaterialCardView {
        val (card, body) = makeCard()
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }

        val btnClearDict = MaterialButton(
            this,
            null,
            MaterialR.attr.materialButtonOutlinedStyle
        ).apply {
            text = getString(R.string.settings_clear_user_dict)
            isAllCaps = false
            cornerRadius = dp(999)
            attachSpringPressEffect()
            setOnClickListener { confirmClearDict() }
        }
        col.addView(
            btnClearDict,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        val errorColor = MaterialColors.getColor(
            this,
            AppCompatR.attr.colorError,
            AnarColorTokens.resolvePrimary(this)
        )
        val btnResetDefaults = MaterialButton(
            this,
            null,
            MaterialR.attr.materialButtonOutlinedStyle
        ).apply {
            text = getString(R.string.settings_reset_defaults)
            isAllCaps = false
            cornerRadius = dp(999)
            attachSpringPressEffect()
            setTextColor(errorColor)
            strokeColor = ColorStateList.valueOf(ColorUtils.setAlphaComponent(errorColor, 140))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
            }
            setOnClickListener { confirmResetDefaults() }
        }
        col.addView(btnResetDefaults)
        body.addView(col)
        return card
    }

    private fun showFontPickerDialog() {
        val options = Fonts.ALL
        val currentId = store.font
        val adapter = object : ArrayAdapter<FontOption>(this, 0, options) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val item = options[position]
                val row = (convertView as? LinearLayout) ?: LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(20), dp(12), dp(20), dp(12))

                    val radio = RadioButton(context).apply {
                        id = android.R.id.checkbox
                        isClickable = false
                        isFocusable = false
                    }
                    addView(radio)

                    val col = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(
                            0,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            1f
                        ).apply { marginStart = dp(12) }
                        addView(TextView(context).apply {
                            id = android.R.id.text1
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                            typeface = Typeface.DEFAULT_BOLD
                            setTextColor(AnarColorTokens.resolveOnSurface(context))
                        })
                        addView(TextView(context).apply {
                            id = android.R.id.text2
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
                            setTextColor(AnarColorTokens.resolveOnSurfaceVariant(context))
                            setPadding(0, dp(2), 0, 0)
                        })
                    }
                    addView(col)
                }

                row.findViewById<RadioButton>(android.R.id.checkbox).isChecked = (item.id == currentId)
                val titleTv = row.findViewById<TextView>(android.R.id.text1)
                val sampleTv = row.findViewById<TextView>(android.R.id.text2)
                titleTv.text = if (item.id == "system") {
                    getString(R.string.settings_font_system)
                } else {
                    item.label
                }
                sampleTv.text = getString(R.string.settings_font_preview_sample)
                sampleTv.typeface = Fonts.load(context, item.id)
                return row
            }
        }

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.settings_font)
            .setAdapter(adapter) { dialog, which ->
                val chosen = options[which]
                store.font = chosen.id
                updateFontPreviewText()
                dialog.dismiss()
            }
            .setNegativeButton(R.string.dialog_cancel, null)
            .show()
    }

    private fun updateFontPreviewText() {
        val currentId = store.font
        fontNameView.text = if (currentId == "system") {
            getString(R.string.settings_font_system)
        } else {
            Fonts.labelOf(currentId)
        }
        fontPreviewView.typeface = Fonts.load(this, currentId)
    }

    private fun confirmClearDict() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.settings_clear_confirm_title)
            .setMessage(R.string.settings_clear_confirm_msg)
            .setPositiveButton(R.string.dialog_confirm) { _, _ ->
                store.clearUserDict()
                Snackbar.make(rootScroll, R.string.settings_clear_done, Snackbar.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.dialog_cancel, null)
            .show()
    }

    private fun confirmResetDefaults() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.settings_reset_confirm_title)
            .setMessage(R.string.settings_reset_confirm_msg)
            .setPositiveButton(R.string.dialog_confirm) { _, _ ->
                val prevTheme = store.themeMode
                val prevDynamic = store.useDynamicColor
                store.resetToDefaults()

                // Smoothly animate controls back to factory defaults
                layoutToggle.setSelectedIndex(
                    if (store.defaultLayout == "uly") 1 else 0,
                    animate = true,
                    notify = false
                )
                themeToggle.setSelectedIndex(
                    SettingsStore.THEME_MODES.indexOf(store.themeMode).coerceAtLeast(0),
                    animate = true,
                    notify = false
                )
                heightSlider.setSelectedIndex(
                    store.keyboardHeightIndex,
                    animate = true,
                    notify = false
                )
                updateFontPreviewText()

                suppressSwitchCallbacks = true
                try {
                    switchSyncCallbacks.forEach { it() }
                } finally {
                    suppressSwitchCallbacks = false
                }

                if (prevTheme != store.themeMode) {
                    AppTheme.apply(store.themeMode)
                } else if (prevDynamic != store.useDynamicColor) {
                    recreate()
                }
                Snackbar.make(rootScroll, R.string.settings_reset_done, Snackbar.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.dialog_cancel, null)
            .show()
    }

    private fun makeSectionHeader(textRes: Int): TextView = TextView(this).apply {
        text = getString(textRes)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(AnarColorTokens.resolvePrimary(context))
        setPadding(dp(8), dp(18), dp(8), dp(8))
    }

    private fun makeCard(topMarginDp: Int = 0, bottomMarginDp: Int = 4): Pair<MaterialCardView, LinearLayout> {
        val card = MaterialCardView(this).apply {
            radius = dp(22).toFloat()
            cardElevation = 0f
            strokeWidth = dp(1)
            setStrokeColor(
                ColorStateList.valueOf(
                    ColorUtils.setAlphaComponent(
                        AnarColorTokens.resolveOutlineVariant(context),
                        95
                    )
                )
            )
            setCardBackgroundColor(AnarColorTokens.resolveSurfaceContainerLow(context))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(topMarginDp)
                bottomMargin = dp(bottomMarginDp)
            }
        }
        val inner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        card.addView(inner)
        return card to inner
    }

    private fun makeFieldLabel(textRes: Int): TextView = TextView(this).apply {
        text = getString(textRes)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(AnarColorTokens.resolveOnSurface(context))
        setPadding(dp(2), 0, dp(2), dp(6))
    }

    private fun makeDivider(): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply {
            marginStart = dp(16)
            marginEnd = dp(16)
        }
        setBackgroundColor(ColorUtils.setAlphaComponent(AnarColorTokens.resolveOutlineVariant(context), 95))
    }

    private fun addSwitchRow(
        parent: LinearLayout,
        titleRes: Int,
        descRes: Int?,
        getter: () -> Boolean,
        setter: (Boolean) -> Unit
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(13), dp(16), dp(13))
            val outVal = TypedValue()
            context.theme.resolveAttribute(android.R.attr.selectableItemBackground, outVal, true)
            setBackgroundResource(outVal.resourceId)
            isClickable = true
            isFocusable = true
        }

        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(12)
            }
        }

        val titleTv = TextView(this).apply {
            text = getString(titleRes)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            setTextColor(AnarColorTokens.resolveOnSurface(context))
        }
        textCol.addView(titleTv)

        if (descRes != null) {
            val descTv = TextView(this).apply {
                text = getString(descRes)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTextColor(AnarColorTokens.resolveOnSurfaceVariant(context))
                setPadding(0, dp(2), 0, 0)
            }
            textCol.addView(descTv)
        }
        row.addView(textCol)

        val sw = MaterialSwitch(this).apply {
            isChecked = getter()
            setOnCheckedChangeListener { _, isChecked ->
                if (!suppressSwitchCallbacks) {
                    setter(isChecked)
                }
            }
        }
        row.addView(sw)

        row.setOnClickListener { sw.toggle() }
        switchSyncCallbacks.add {
            sw.isChecked = getter()
        }

        parent.addView(row)
    }

    private fun pillBg(color: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(999).toFloat()
        setColor(color)
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).roundToInt()

    companion object {
        private const val REQ_POST_NOTIFICATIONS = 1001
        private const val ANAR_DICT_PACKAGE = "com.siqyin.anardictionary"
        private const val ANAR_DICT_REPO_URL = "https://github.com/SiqYin/anar-dictionary"
        private const val ANAR_DICT_RELEASE_URL = "https://github.com/SiqYin/anar-dictionary/releases/latest"
    }
}
