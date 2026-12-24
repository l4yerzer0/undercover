package com.undercover.vpn.compose.screen.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.undercover.vpn.R
import com.undercover.vpn.compose.topbar.OverrideTopBar
import com.undercover.vpn.database.ThemeState
import com.undercover.vpn.shared.ui.components.DossierBottomNav
import com.undercover.vpn.shared.ui.components.DossierButton
import com.undercover.vpn.shared.ui.components.DossierNavItem
import com.undercover.vpn.shared.ui.components.DossierSwitch
import com.undercover.vpn.shared.ui.theme.DossierTheme
import com.undercover.vpn.shared.ui.theme.studio.BackgroundMode
import com.undercover.vpn.shared.ui.theme.studio.BottomNavStyle
import com.undercover.vpn.shared.ui.theme.studio.ButtonStyle
import com.undercover.vpn.shared.ui.theme.studio.CustomThemeSpec
import com.undercover.vpn.shared.ui.theme.studio.DensityMode
import com.undercover.vpn.shared.ui.theme.studio.DividerStyle
import com.undercover.vpn.shared.ui.theme.studio.FontChoice
import com.undercover.vpn.shared.ui.theme.studio.ThemeBackground
import com.undercover.vpn.shared.ui.theme.studio.ThemeColorUtils
import com.undercover.vpn.shared.ui.theme.studio.ThemePresets
import com.undercover.vpn.shared.ui.theme.studio.ThemeShareLink
import com.undercover.vpn.shared.ui.theme.studio.ThemeSpecCodec
import com.undercover.vpn.shared.ui.theme.studio.SwitchStyle
import com.undercover.vpn.utils.ThemeAssetLoader
import kotlin.math.roundToInt

private val STUDIO_SWATCHES = listOf(
    "#0C0C0C", "#000000", "#141416", "#0E121B", "#1A1530", "#050A06",
    "#EDE7D9", "#F4EFE6", "#F7F7F5", "#FFFFFF", "#8FE3B0", "#3BFF88",
    "#00D4FF", "#8FB4FF", "#7CE8D8", "#007AFF", "#FF5A1F", "#E55D5D",
    "#A78BFA", "#F59E0B",
)

private enum class StudioTab(val title: String) {
    COLORS("Цвета"),
    SHAPE("Форма"),
    FONTS("Шрифты"),
    CONTROLS("Элементы"),
    LAYOUT("Фон и сетка"),
}

private enum class PaletteRole(val label: String) {
    PRIMARY("Основной / акцент"),
    SECONDARY("Вторичный"),
    BACKGROUND("Фон экрана"),
    SURFACE_CONTAINER("Фон карточек"),
    ON_BACKGROUND("Текст"),
    ON_PRIMARY("Текст на кнопке"),
    ERROR("Ошибка"),
    GRADIENT_END("Конец градиента"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeStudioScreen(navController: NavController) {
    OverrideTopBar { }

    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val savedThemes by ThemeState.savedThemesFlow.collectAsState()
    val currentCustom by ThemeState.customThemeSpecFlow.collectAsState()
    val themeMode by ThemeState.themeFlow.collectAsState()

    val initialSpec = remember {
        currentCustom ?: when (themeMode) {
            1 -> ThemePresets.DossierLight
            2 -> ThemePresets.DossierDark
            else -> if (systemDark) ThemePresets.DossierDark else ThemePresets.DossierLight
        }
    }

    var draft by remember { mutableStateOf(initialSpec) }
    val draftCustomFont = remember(draft.typography.customFontPath) {
        ThemeAssetLoader.loadFontFamily(draft.typography.customFontPath)
    }
    val draftWallpaper = remember(draft.background.imagePath) {
        ThemeAssetLoader.loadBackgroundImage(draft.background.imagePath)
    }
    val fontPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val savedPath = ThemeAssetLoader.importFont(context, uri)
            if (savedPath != null) {
                draft = draft.copy(
                    typography = draft.typography.copy(
                        headingFont = FontChoice.CUSTOM,
                        bodyFont = FontChoice.CUSTOM,
                        customFontPath = savedPath,
                    ),
                )
                Toast.makeText(context, "Шрифт загружен", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Не удалось загрузить файл шрифта (нужен TTF/OTF)", Toast.LENGTH_SHORT).show()
            }
        }
    }
    val wallpaperPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val savedPath = ThemeAssetLoader.importWallpaper(context, uri)
            if (savedPath != null) {
                draft = draft.copy(
                    background = draft.background.copy(imagePath = savedPath),
                )
                Toast.makeText(context, "Обои установлены", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Не удалось загрузить изображение", Toast.LENGTH_SHORT).show()
            }
        }
    }
    var selectedTab by remember { mutableIntStateOf(0) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var saveName by remember { mutableStateOf(draft.name) }
    var importJsonText by remember { mutableStateOf("") }
    var editingRole by remember { mutableStateOf<PaletteRole?>(null) }

    val primaryBgContrast = remember(draft.palette) {
        ThemeColorUtils.contrastRatio(
            ThemeColorUtils.parseColor(draft.palette.onBackground),
            ThemeColorUtils.parseColor(draft.palette.background),
        )
    }
    val btnContrast = remember(draft.palette) {
        ThemeColorUtils.contrastRatio(
            ThemeColorUtils.parseColor(draft.palette.onPrimary),
            ThemeColorUtils.parseColor(draft.palette.primary),
        )
    }
    val lowContrast = primaryBgContrast < 3.5 || btnContrast < 3.5

    fun roleHex(role: PaletteRole): String = when (role) {
        PaletteRole.PRIMARY -> draft.palette.primary
        PaletteRole.SECONDARY -> draft.palette.secondary
        PaletteRole.BACKGROUND -> draft.palette.background
        PaletteRole.SURFACE_CONTAINER -> draft.palette.surfaceContainer
        PaletteRole.ON_BACKGROUND -> draft.palette.onBackground
        PaletteRole.ON_PRIMARY -> draft.palette.onPrimary
        PaletteRole.ERROR -> draft.palette.error
        PaletteRole.GRADIENT_END -> draft.background.gradientEndHex
    }

    fun updateRoleHex(role: PaletteRole, hex: String) {
        val norm = ThemeColorUtils.normalizeHex(hex, roleHex(role))
        draft = when (role) {
            PaletteRole.PRIMARY -> draft.copy(palette = draft.palette.copy(primary = norm))
            PaletteRole.SECONDARY -> draft.copy(palette = draft.palette.copy(secondary = norm))
            PaletteRole.BACKGROUND -> draft.copy(
                palette = draft.palette.copy(background = norm, surface = norm),
                isDark = ThemeColorUtils.relativeLuminance(ThemeColorUtils.parseColor(norm)) < 0.35,
            )
            PaletteRole.SURFACE_CONTAINER -> draft.copy(palette = draft.palette.copy(surfaceContainer = norm))
            PaletteRole.ON_BACKGROUND -> draft.copy(palette = draft.palette.copy(onBackground = norm, onSurface = norm))
            PaletteRole.ON_PRIMARY -> draft.copy(palette = draft.palette.copy(onPrimary = norm))
            PaletteRole.ERROR -> draft.copy(palette = draft.palette.copy(error = norm))
            PaletteRole.GRADIENT_END -> draft.copy(background = draft.background.copy(gradientEndHex = norm))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clickable { navController.navigateUp() },
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.content_description_back),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "КОНСТРУКТОР ТЕМ",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box {
                IconButton(onClick = { showOverflowMenu = true }) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Меню",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                DropdownMenu(
                    expanded = showOverflowMenu,
                    onDismissRequest = { showOverflowMenu = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Поделиться ссылкой (undercover://)") },
                        leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                        onClick = {
                            showOverflowMenu = false
                            val link = ThemeShareLink.encode(draft)
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Undercover Theme Link", link))
                            Toast.makeText(context, "Ссылка на тему скопирована", Toast.LENGTH_SHORT).show()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Экспортировать JSON") },
                        leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                        onClick = {
                            showOverflowMenu = false
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Undercover Theme", ThemeSpecCodec.toJson(draft)))
                            Toast.makeText(context, "JSON темы скопирован", Toast.LENGTH_SHORT).show()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Импортировать JSON") },
                        leadingIcon = { Icon(Icons.Default.ContentPaste, contentDescription = null) },
                        onClick = {
                            showOverflowMenu = false
                            importJsonText = ""
                            showImportDialog = true
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Авто-контраст") },
                        onClick = {
                            showOverflowMenu = false
                            draft = draft.copy(palette = ThemeColorUtils.fixPaletteContrast(draft.palette))
                            Toast.makeText(context, "Контраст выровнен", Toast.LENGTH_SHORT).show()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Сбросить к Dossier Classic") },
                        onClick = {
                            showOverflowMenu = false
                            ThemeState.resetCustomTheme()
                            ThemeState.setTheme(0)
                            draft = if (systemDark) ThemePresets.DossierDark else ThemePresets.DossierLight
                            Toast.makeText(context, "Тема сброшена", Toast.LENGTH_SHORT).show()
                        },
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            // Live Preview Card rendered inside the draft theme itself!
            DossierTheme(
                spec = draft,
                customFontFamily = draftCustomFont,
                backgroundImage = draftWallpaper,
            ) {
                LiveThemePreviewCard(spec = draft)
            }

            if (lowContrast) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
                        .background(MaterialTheme.colorScheme.error.copy(alpha = 0.08f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Низкий контраст текста",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = {
                            draft = draft.copy(palette = ThemeColorUtils.fixPaletteContrast(draft.palette))
                        },
                    ) {
                        Text("Исправить", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Presets Row
            Text(
                text = "ГОТОВЫЕ ПРЕСЕТЫ",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ThemePresets.ALL.forEach { preset ->
                    PresetChip(
                        preset = preset,
                        selected = draft.id == preset.id,
                        onClick = { draft = preset },
                    )
                }
            }

            if (savedThemes.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "СОХРАНЁННЫЕ ТЕМЫ",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                )
                Spacer(modifier = Modifier.height(8.dp))
                savedThemes.forEach { saved ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { draft = saved }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(ThemeColorUtils.parseColor(saved.palette.primary))
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = saved.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { ThemeState.deleteSavedTheme(saved.id) }) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Удалить",
                                tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Section Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StudioTab.entries.forEachIndexed { idx, tab ->
                    val isSelected = selectedTab == idx
                    Box(
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceContainer,
                            )
                            .clickable { selectedTab = idx }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = tab.title,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            when (StudioTab.entries[selectedTab]) {
                StudioTab.COLORS -> {
                    PaletteRole.entries.forEach { role ->
                        val hex = roleHex(role)
                        ColorRoleRow(
                            label = role.label,
                            hex = hex,
                            onClick = { editingRole = role },
                        )
                    }
                }

                StudioTab.SHAPE -> {
                    StudioSlider(
                        label = "Скругление кнопок",
                        valueText = "${draft.shape.buttonRadiusDp.roundToInt()} dp",
                        value = draft.shape.buttonRadiusDp,
                        valueRange = 0f..28f,
                        onValueChange = { draft = draft.copy(shape = draft.shape.copy(buttonRadiusDp = it)) },
                    )
                    StudioSlider(
                        label = "Скругление карточек",
                        valueText = "${draft.shape.cardRadiusDp.roundToInt()} dp",
                        value = draft.shape.cardRadiusDp,
                        valueRange = 0f..28f,
                        onValueChange = { draft = draft.copy(shape = draft.shape.copy(cardRadiusDp = it)) },
                    )
                    StudioSlider(
                        label = "Скругление полей ввода",
                        valueText = "${draft.shape.inputRadiusDp.roundToInt()} dp",
                        value = draft.shape.inputRadiusDp,
                        valueRange = 0f..24f,
                        onValueChange = { draft = draft.copy(shape = draft.shape.copy(inputRadiusDp = it)) },
                    )
                    StudioSlider(
                        label = "Скругление бейджей и чипов",
                        valueText = "${draft.shape.chipRadiusDp.roundToInt()} dp",
                        value = draft.shape.chipRadiusDp,
                        valueRange = 0f..20f,
                        onValueChange = { draft = draft.copy(shape = draft.shape.copy(chipRadiusDp = it)) },
                    )
                    StudioSlider(
                        label = "Толщина обводок",
                        valueText = "${(draft.shape.borderWidthDp * 10).roundToInt() / 10f} dp",
                        value = draft.shape.borderWidthDp,
                        valueRange = 0f..3f,
                        onValueChange = { draft = draft.copy(shape = draft.shape.copy(borderWidthDp = it)) },
                    )
                    StudioSwitchRow(
                        label = "Показывать рамки элементов",
                        checked = draft.shape.showBorders,
                        onCheckedChange = { draft = draft.copy(shape = draft.shape.copy(showBorders = it)) },
                    )
                }

                StudioTab.FONTS -> {
                    StudioOptionGroup(
                        title = "Шрифт заголовков",
                        options = FontChoice.entries,
                        selected = draft.typography.headingFont,
                        labelOf = { it.name },
                        onSelect = { draft = draft.copy(typography = draft.typography.copy(headingFont = it)) },
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    StudioOptionGroup(
                        title = "Шрифт основного текста",
                        options = FontChoice.entries,
                        selected = draft.typography.bodyFont,
                        labelOf = { it.name },
                        onSelect = { draft = draft.copy(typography = draft.typography.copy(bodyFont = it)) },
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    StudioSlider(
                        label = "Масштаб текста",
                        valueText = "${(draft.typography.fontScale * 100).roundToInt()}%",
                        value = draft.typography.fontScale,
                        valueRange = 0.85f..1.25f,
                        onValueChange = { draft = draft.copy(typography = draft.typography.copy(fontScale = it)) },
                    )
                    StudioSlider(
                        label = "Межбуквенный интервал",
                        valueText = "${(draft.typography.letterSpacingScale * 100).roundToInt()}%",
                        value = draft.typography.letterSpacingScale,
                        valueRange = 0f..1.5f,
                        onValueChange = { draft = draft.copy(typography = draft.typography.copy(letterSpacingScale = it)) },
                    )
                    StudioSwitchRow(
                        label = "Заголовки в ВЕРХНЕМ РЕГИСТРЕ",
                        checked = draft.typography.uppercaseHeaders,
                        onCheckedChange = { draft = draft.copy(typography = draft.typography.copy(uppercaseHeaders = it)) },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextButton(
                            onClick = { fontPickerLauncher.launch(arrayOf("font/ttf", "font/otf", "application/x-font-ttf", "application/octet-stream")) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) {
                            Text(if (draft.typography.customFontPath.isBlank()) "Выбрать TTF/OTF шрифт" else "Сменить свой шрифт")
                        }
                        if (draft.typography.customFontPath.isNotBlank()) {
                            TextButton(
                                onClick = {
                                    draft = draft.copy(
                                        typography = draft.typography.copy(
                                            customFontPath = "",
                                            headingFont = FontChoice.SERIF,
                                            bodyFont = FontChoice.MONO,
                                        ),
                                    )
                                },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Убрать")
                            }
                        }
                    }
                }

                StudioTab.CONTROLS -> {
                    StudioOptionGroup(
                        title = "Стиль переключателей",
                        options = SwitchStyle.entries,
                        selected = draft.components.switchStyle,
                        labelOf = {
                            when (it) {
                                SwitchStyle.SQUARE_DOSSIER -> "Dossier"
                                SwitchStyle.PILL_IOS -> "iOS Pill"
                                SwitchStyle.MINIMAL -> "Minimal"
                            }
                        },
                        onSelect = { draft = draft.copy(components = draft.components.copy(switchStyle = it)) },
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    StudioOptionGroup(
                        title = "Стиль кнопок",
                        options = ButtonStyle.entries,
                        selected = draft.components.buttonStyle,
                        labelOf = {
                            when (it) {
                                ButtonStyle.SOLID -> "Залитая"
                                ButtonStyle.OUTLINED -> "Контур"
                                ButtonStyle.SOFT_TONAL -> "Мягкая"
                            }
                        },
                        onSelect = { draft = draft.copy(components = draft.components.copy(buttonStyle = it)) },
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    StudioOptionGroup(
                        title = "Нижняя панель",
                        options = BottomNavStyle.entries,
                        selected = draft.components.bottomNavStyle,
                        labelOf = {
                            when (it) {
                                BottomNavStyle.LINE_TABS -> "Линия"
                                BottomNavStyle.PILL_INDICATOR -> "Капсула"
                                BottomNavStyle.FLOATING_BAR -> "Плавающая"
                            }
                        },
                        onSelect = { draft = draft.copy(components = draft.components.copy(bottomNavStyle = it)) },
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    StudioOptionGroup(
                        title = "Разделители списков",
                        options = DividerStyle.entries,
                        selected = draft.components.dividerStyle,
                        labelOf = {
                            when (it) {
                                DividerStyle.HAIRLINE -> "Тонкие"
                                DividerStyle.STRONG -> "Контрастные"
                                DividerStyle.NONE -> "Без линий"
                            }
                        },
                        onSelect = { draft = draft.copy(components = draft.components.copy(dividerStyle = it)) },
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    StudioSwitchRow(
                        label = "Подписи в нижней панели",
                        checked = draft.components.bottomNavLabels,
                        onCheckedChange = { draft = draft.copy(components = draft.components.copy(bottomNavLabels = it)) },
                    )
                }

                StudioTab.LAYOUT -> {
                    StudioOptionGroup(
                        title = "Тип фона",
                        options = BackgroundMode.entries,
                        selected = draft.background.mode,
                        labelOf = {
                            when (it) {
                                BackgroundMode.SOLID -> "Сплошной"
                                BackgroundMode.GRADIENT -> "Градиент"
                                BackgroundMode.DOT_GRID -> "Точки"
                                BackgroundMode.SCANLINES -> "Scanlines"
                            }
                        },
                        onSelect = { draft = draft.copy(background = draft.background.copy(mode = it)) },
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    StudioSlider(
                        label = "Прозрачность узора",
                        valueText = "${(draft.background.patternAlpha * 100).roundToInt()}%",
                        value = draft.background.patternAlpha,
                        valueRange = 0f..0.25f,
                        onValueChange = { draft = draft.copy(background = draft.background.copy(patternAlpha = it)) },
                    )
                    StudioSlider(
                        label = "Непрозрачность карточек",
                        valueText = "${(draft.background.cardOpacity * 100).roundToInt()}%",
                        value = draft.background.cardOpacity,
                        valueRange = 0.65f..1.0f,
                        onValueChange = { draft = draft.copy(background = draft.background.copy(cardOpacity = it)) },
                    )
                    StudioOptionGroup(
                        title = "Плотность",
                        options = DensityMode.entries,
                        selected = draft.layout.density,
                        labelOf = {
                            when (it) {
                                DensityMode.COMPACT -> "Компактная"
                                DensityMode.DEFAULT -> "Обычная"
                                DensityMode.COMFORTABLE -> "Свободная"
                            }
                        },
                        onSelect = { density ->
                            val (screenPad, secGap, rowPad) = when (density) {
                                DensityMode.COMPACT -> Triple(16f, 20f, 10f)
                                DensityMode.DEFAULT -> Triple(20f, 28f, 14f)
                                DensityMode.COMFORTABLE -> Triple(22f, 32f, 16f)
                            }
                            draft = draft.copy(
                                layout = draft.layout.copy(
                                    density = density,
                                    screenPaddingDp = screenPad,
                                    sectionSpacingDp = secGap,
                                    rowVerticalPaddingDp = rowPad,
                                ),
                            )
                        },
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    StudioSlider(
                        label = "Боковые отступы экрана",
                        valueText = "${draft.layout.screenPaddingDp.roundToInt()} dp",
                        value = draft.layout.screenPaddingDp,
                        valueRange = 14f..28f,
                        onValueChange = { draft = draft.copy(layout = draft.layout.copy(screenPaddingDp = it)) },
                    )
                    StudioSlider(
                        label = "Отступ между секциями",
                        valueText = "${draft.layout.sectionSpacingDp.roundToInt()} dp",
                        value = draft.layout.sectionSpacingDp,
                        valueRange = 16f..40f,
                        onValueChange = { draft = draft.copy(layout = draft.layout.copy(sectionSpacingDp = it)) },
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextButton(
                            onClick = { wallpaperPickerLauncher.launch("image/*") },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) {
                            Text(if (draft.background.imagePath.isBlank()) "Выбрать фоновое изображение" else "Сменить обои")
                        }
                        if (draft.background.imagePath.isNotBlank()) {
                            TextButton(
                                onClick = {
                                    draft = draft.copy(background = draft.background.copy(imagePath = ""))
                                },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Убрать")
                            }
                        }
                    }
                    if (draft.background.imagePath.isNotBlank()) {
                        StudioSlider(
                            label = "Затемнение обоев",
                            valueText = "${(draft.background.imageDimAlpha * 100).roundToInt()}%",
                            value = draft.background.imageDimAlpha,
                            valueRange = 0f..0.9f,
                            onValueChange = { draft = draft.copy(background = draft.background.copy(imageDimAlpha = it)) },
                        )
                        StudioSlider(
                            label = "Размытие обоев (Blur)",
                            valueText = "${draft.background.imageBlurDp.roundToInt()} dp",
                            value = draft.background.imageBlurDp,
                            valueRange = 0f..24f,
                            onValueChange = { draft = draft.copy(background = draft.background.copy(imageBlurDp = it)) },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }

        // Bottom Action Bar in Safe Area
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 2.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TextButton(
                    onClick = {
                        saveName = if (draft.name.isBlank()) "Моя тема" else draft.name
                        showSaveDialog = true
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Сохранить")
                }
                Box(modifier = Modifier.weight(1f)) {
                    DossierButton(
                        text = "ПРИМЕНИТЬ",
                        isOutlined = false,
                        onClick = {
                            val toApply = draft.clamped()
                            ThemeState.applyCustomTheme(toApply)
                            Toast.makeText(context, "Тема «${toApply.name}» применена", Toast.LENGTH_SHORT).show()
                        },
                    )
                }
            }
        }
    }

    // Color Picker Dialog
    editingRole?.let { role ->
        var hexInput by remember(role) { mutableStateOf(roleHex(role)) }
        AlertDialog(
            onDismissRequest = { editingRole = null },
            title = { Text(role.label) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = hexInput,
                        onValueChange = { hexInput = it },
                        label = { Text("HEX (#RRGGBB)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val rows = STUDIO_SWATCHES.chunked(5)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        rows.forEach { rowColors ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                rowColors.forEach { swatch ->
                                    val c = ThemeColorUtils.parseColor(swatch)
                                    val isCurrent = hexInput.equals(swatch, ignoreCase = true)
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(34.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(c)
                                            .border(
                                                width = if (isCurrent) 2.dp else 1.dp,
                                                color = if (isCurrent) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.outlineVariant,
                                                shape = RoundedCornerShape(8.dp),
                                            )
                                            .clickable { hexInput = swatch },
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        updateRoleHex(role, hexInput)
                        editingRole = null
                    },
                ) { Text("Готово") }
            },
            dismissButton = {
                TextButton(onClick = { editingRole = null }) { Text("Отмена") }
            },
        )
    }

    // Save Theme Dialog
    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Сохранить тему") },
            text = {
                OutlinedTextField(
                    value = saveName,
                    onValueChange = { saveName = it },
                    label = { Text("Название") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val cleanName = saveName.trim().ifEmpty { "Моя тема" }
                        val customId = if (ThemePresets.byId(draft.id) != null) {
                            "custom-${System.currentTimeMillis()}"
                        } else {
                            draft.id
                        }
                        val saved = draft.copy(id = customId, name = cleanName).clamped()
                        draft = saved
                        ThemeState.saveCustomTheme(saved)
                        ThemeState.applyCustomTheme(saved)
                        showSaveDialog = false
                        Toast.makeText(context, "Сохранено: $cleanName", Toast.LENGTH_SHORT).show()
                    },
                ) { Text("Сохранить") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Отмена") }
            },
        )
    }

    // Import JSON Dialog
    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Импорт темы (JSON)") },
            text = {
                OutlinedTextField(
                    value = importJsonText,
                    onValueChange = { importJsonText = it },
                    label = { Text("Вставьте JSON темы") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp),
                    maxLines = 8,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val parsed = ThemeSpecCodec.fromJson(importJsonText)
                        if (parsed != null) {
                            draft = parsed
                            showImportDialog = false
                            Toast.makeText(context, "Загружена тема «${parsed.name}»", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Неверный формат JSON", Toast.LENGTH_SHORT).show()
                        }
                    },
                ) { Text("Загрузить") }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("Отмена") }
            },
        )
    }
}

@Composable
private fun LiveThemePreviewCard(spec: CustomThemeSpec) {
    val cardShape = RoundedCornerShape(spec.shape.cardRadiusDp.dp)
    val borderWidth = if (spec.shape.showBorders) spec.shape.borderWidthDp.coerceAtLeast(1f).dp else 0.dp
    var previewSwitch by remember { mutableStateOf(true) }

    ThemeBackground(
        spec = spec,
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .then(
                if (borderWidth > 0.dp) {
                    Modifier.border(borderWidth, MaterialTheme.colorScheme.outlineVariant, cardShape)
                } else {
                    Modifier
                },
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondary),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (spec.typography.uppercaseHeaders) "CONNECTED // PREVIEW" else "Connected · Preview",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                    )
                }
                DossierSwitch(checked = previewSwitch, onCheckedChange = { previewSwitch = it })
            }

            Surface(
                shape = cardShape,
                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = spec.background.cardOpacity),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = spec.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Живой предпросмотр: цвета, шрифты, скругления",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    )
                }
            }

            DossierButton(
                text = if (spec.typography.uppercaseHeaders) "ПОДКЛЮЧИТЬСЯ" else "Подключиться",
                isOutlined = false,
                onClick = { previewSwitch = !previewSwitch },
            )

            DossierBottomNav(
                items = listOf(
                    DossierNavItem("Главная", Icons.Default.Dashboard),
                    DossierNavItem("Узлы", Icons.Default.SwapHoriz),
                    DossierNavItem("Настройки", Icons.Default.Settings, hasBadge = true),
                ),
                selectedIndex = 0,
                onItemSelected = {},
            )
        }
    }
}

@Composable
private fun PresetChip(
    preset: CustomThemeSpec,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bg = ThemeColorUtils.parseColor(preset.palette.background)
    val primary = ThemeColorUtils.parseColor(preset.palette.primary)
    val secondary = ThemeColorUtils.parseColor(preset.palette.secondary)
    val shape = RoundedCornerShape(10.dp)

    Column(
        modifier = Modifier
            .width(126.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape = shape,
            )
            .clickable { onClick() }
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(16.dp).clip(CircleShape).background(bg).border(1.dp, Color.Gray.copy(alpha = 0.4f), CircleShape))
            Box(Modifier.size(16.dp).clip(CircleShape).background(primary))
            Box(Modifier.size(16.dp).clip(CircleShape).background(secondary))
        }
        Text(
            text = preset.name,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ColorRoleRow(
    label: String,
    hex: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { onClick() }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = hex,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(ThemeColorUtils.parseColor(hex))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp)),
            )
        }
    }
}

@Composable
private fun StudioSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(text = valueText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = valueRange)
    }
}

@Composable
private fun StudioSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(16.dp))
        DossierSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun <T> StudioOptionGroup(
    title: String,
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { option ->
                val isSelected = option == selected
                Box(
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceContainer,
                        )
                        .border(
                            1.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(8.dp),
                        )
                        .clickable { onSelect(option) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = labelOf(option),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}
