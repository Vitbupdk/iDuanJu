package app.iduanju.ui.profile

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Tv
import kotlinx.coroutines.launch
import java.util.Locale
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.iduanju.IdjApp
import app.iduanju.ui.LocalNavigate
import app.iduanju.ui.components.DS
import app.iduanju.ui.components.GlassConfirm
import app.iduanju.ui.components.GlassSlider
import app.iduanju.ui.components.GlassTextField
import app.iduanju.ui.components.Motion
import app.iduanju.ui.player.DanmakuPrefs
import app.iduanju.ui.player.PlayerPrefs
import app.iduanju.ui.theme.IdjThemeColors
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * iOS SourcesView (我的 → 片源管理): 内置 sources, adult gate (with 18+ confirmation), 插件与采集站 link,
 * playback options. The 红果 device override is an advanced option, folded at the bottom.
 */
@Composable
fun SourcesScreen(onBack: () -> Unit) {
    val c = IdjThemeColors
    val ia = IdjApp.instance
    val ctx = LocalContext.current
    val go = LocalNavigate.current
    var confirmAdult by remember { mutableStateOf(false) }
    var adStrip by remember { mutableStateOf(app.iduanju.core.hls.HLSAdFilter.enabled) }
    var prefetch by remember { mutableStateOf(ia.settings.prefetchEnabled) }
    var cacheMB by remember { mutableIntStateOf(ia.settings.playbackCacheMB) }
    val speedOptions = remember { listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f) }
    var defaultSpeed by remember {
        val saved = PlayerPrefs.getSpeed(ctx)
        mutableFloatStateOf(speedOptions.minByOrNull { abs(it - saved) } ?: 1.0f)
    }
    var autoNext by remember { mutableStateOf(PlayerPrefs.getAutoNext(ctx)) }
    var autoContinueNextDrama by remember { mutableStateOf(PlayerPrefs.getAutoContinueNextDrama(ctx)) }
    var danmakuOn by remember { mutableStateOf(PlayerPrefs.getDanmaku(ctx)) }
    var message by remember { mutableStateOf<String?>(null) }
    var tvboxResidueBytes by remember { mutableLongStateOf(0L) }
    val scope = rememberCoroutineScope()
    val adult = ia.cms.adultUnlocked
    LaunchedEffect(Unit) { tvboxResidueBytes = ia.tvbox.jarSandboxBytes() }

    SettingsPage("Quản lý nguồn", onBack) {
        Group("Kênh tính năng trang chủ", footer = "Bật hoặc ẩn Kênh, Truyện tranh, Tiểu thuyết, Nhạc trên thanh trang chủ; vẫn có thể bật lại trong «Tôi» hoặc Cài đặt.") {
            SwitchRow("Kênh", ProfileIcons.telegram, "Hiện thẻ «Kênh» trên trang chủ", ia.settings.showChannelsTab) {
                ia.settings.updateShowChannelsTab(it)
            }
            RowDivider()
            SwitchRow("Truyện tranh", ProfileIcons.manga, "Hiện thẻ «Truyện tranh» trên trang chủ", ia.settings.showMangaTab) {
                ia.settings.updateShowMangaTab(it)
            }
            RowDivider()
            SwitchRow("Mục Tiểu thuyết dưới", Icons.Filled.MenuBook, "Hiện mục «Tiểu thuyết» trên thanh điều hướng dưới (hoặc thanh bên)", ia.settings.showNovelTab) {
                ia.settings.updateShowNovelTab(it)
            }
            RowDivider()
            SwitchRow("Mục Nhạc dưới", Icons.Filled.MusicNote, "Hiện mục «Nhạc» trên thanh điều hướng dưới (hoặc thanh bên)", ia.settings.showMusicTab) {
                ia.settings.updateShowMusicTab(it)
            }
            RowDivider()
            SwitchRow("Mục TVBox dưới", Icons.Filled.Tv, "Mặc định tắt; bật để hiện «TVBox» trên thanh điều hướng", ia.settings.showTVBoxTab) {
                ia.settings.updateShowTVBoxTab(it)
                if (!it) ia.tvbox.unloadJars()
            }
            if (tvboxResidueBytes > 0L) {
                RowDivider()
                val mb = String.format(Locale.US, "%.1f MB", tvboxResidueBytes / (1024.0 * 1024.0))
                LinkRow("Dọn tàn dư TVBox ($mb)", ProfileIcons.reset, sub = "Dọn .so, hộp cát & rác Android/data cũ do TVBox JAR tạo ra") {
                    scope.launch {
                        val r = ia.tvbox.purgeJarSandboxAndResidue()
                        tvboxResidueBytes = ia.tvbox.jarSandboxBytes()
                        val freed = String.format(Locale.US, "%.1f", r.freedBytes / (1024.0 * 1024.0))
                        message = if (r.deletedFiles > 0) "Đã dọn ${r.deletedFiles} tệp tàn dư (giải phóng $freed MB)" else "Đã dọn sạch"
                    }
                }
            }
            RowDivider()
            SwitchRow("Bật nguồn CMS", ProfileIcons.server, "Mặc định tắt; bật để quản lý trong «Plugin» và hiện ở Trang chủ / Tìm kiếm", ia.settings.enableCMS) {
                ia.settings.updateEnableCMS(it)
            }
        }
        Group(if (ia.settings.enableCMS) "Plugin & Nguồn CMS" else "Plugin") {
            LinkRow(
                "Quản lý Plugin",
                ProfileIcons.plugin,
                sub = if (ia.settings.enableCMS) "Nhập gói .idjplugin, nguồn đăng ký, CMS & đăng nhập" else "Nhập gói .idjplugin, nguồn đăng ký & đăng nhập",
            ) { go("plugins") }
        }
        Group("Nội dung 18+ (mặc định ẩn)", footer = "Chỉ hiện plugin, CMS, kênh Telegram và truyện 18+ do bạn cài; vẫn lọc nội dung vị thành niên & không đồng thuận.") {
            SwitchRow("Hiện nguồn 18+", ProfileIcons.film, "Plugin / CMS / Kênh / Truyện 18+ · Chỉ dành cho ≥ 18 tuổi", adult) {
                if (it) confirmAdult = true else { ia.cms.adultUnlocked = false; message = "Đã ẩn nguồn 18+" }
            }
        }
        Group("Cài đặt phát") {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Tốc độ phát mặc định", color = c.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    Text(
                        String.format(Locale.US, if (defaultSpeed % 1f == 0f) "%.1f×" else "%.2f×", defaultSpeed),
                        color = c.accent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(Modifier.height(8.dp))
                PreferencePillRow(
                    labels = listOf("0.75×", "1.0×", "1.25×", "1.5×", "2.0×"),
                    selectedIndex = speedOptions.indexOf(defaultSpeed).coerceAtLeast(0),
                    onSelect = { idx ->
                        val v = speedOptions[idx]
                        defaultSpeed = v
                        PlayerPrefs.setSpeed(ctx, v)
                    },
                )
            }
            RowDivider()
            SwitchRow("Tự phát tập tiếp", ProfileIcons.play, "Tự chuyển tập sau khi phát xong tập hiện tại", autoNext) {
                autoNext = it
                PlayerPrefs.setAutoNext(ctx, it)
            }
            RowDivider()
            SwitchRow("Tự phát phim đề xuất", ProfileIcons.film, "Tự nối tiếp phim ngắn đề xuất sau tập cuối", autoContinueNextDrama) {
                autoContinueNextDrama = it
                PlayerPrefs.setAutoContinueNextDrama(ctx, it)
            }
            RowDivider()
            SwitchRow("Chặn quảng cáo", ProfileIcons.adblock, "Lọc đoạn quảng cáo chèn trong luồng HLS (adjump, đoạn lạ, đoạn lặp)", adStrip) {
                adStrip = it; app.iduanju.core.hls.HLSAdFilter.enabled = it
                ia.settings.adStripEnabled = it
            }
            RowDivider()
            SwitchRow("Tải trước tập tiếp", ProfileIcons.download, "Đệm trước tập tiếp theo khi đang phát để chuyển tập nhanh hơn", prefetch) {
                prefetch = it; ia.settings.prefetchEnabled = it
            }
            RowDivider()
            Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Giới hạn bộ nhớ đệm phát", color = c.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    Text("${cacheMB} MB", color = c.secondary, fontSize = 14.sp)
                }
                GlassSlider(cacheMB.toFloat(), { cacheMB = (it / 100f).roundToInt() * 100 }, valueRange = 100f..2000f, steps = 18,
                    onValueChangeFinished = { ia.settings.playbackCacheMB = cacheMB }, label = "Giới hạn bộ nhớ đệm phát", valueText = { "${it.roundToInt()} MB" })
            }
        }
        Group("Cài đặt bình luận mặc định") {
            SwitchRow("Bật bình luận mặc định", ProfileIcons.telegram, "Tự hiển thị bình luận chạy khi vào trình phát", danmakuOn) {
                danmakuOn = it
                PlayerPrefs.setDanmaku(ctx, it)
            }
            RowDivider()
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Vùng hiển thị bình luận", color = c.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    Text(DanmakuPrefs.areaLabel, color = c.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(8.dp))
                PreferencePillRow(
                    labels = DanmakuPrefs.AREA_STEPS,
                    selectedIndex = DanmakuPrefs.areaLevel,
                    onSelect = { DanmakuPrefs.areaLevel = it },
                )
            }
            RowDivider()
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Tốc độ bình luận", color = c.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    Text(DanmakuPrefs.speedLabel, color = c.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(8.dp))
                PreferencePillRow(
                    labels = DanmakuPrefs.SPEED_LABELS,
                    selectedIndex = DanmakuPrefs.speedLevel,
                    onSelect = { DanmakuPrefs.speedLevel = it },
                )
            }
            RowDivider()
            Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Độ đục bình luận", color = c.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    Text("${(DanmakuPrefs.opacity * 100f).roundToInt()}%", color = c.secondary, fontSize = 14.sp)
                }
                GlassSlider(
                    value = DanmakuPrefs.opacity,
                    onValueChange = { DanmakuPrefs.opacity = it },
                    valueRange = 0.20f..1.0f,
                    steps = 15,
                    label = "Độ đục bình luận",
                    valueText = { "${(it * 100f).roundToInt()}%" },
                )
            }
            RowDivider()
            Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Cỡ chữ bình luận", color = c.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    Text("${DanmakuPrefs.fontSp.roundToInt()} sp", color = c.secondary, fontSize = 14.sp)
                }
                GlassSlider(
                    value = DanmakuPrefs.fontScale,
                    onValueChange = { DanmakuPrefs.fontScale = it },
                    valueRange = 0.65f..1.40f,
                    steps = 14,
                    label = "Cỡ chữ bình luận",
                    valueText = { "${(DanmakuPrefs.BASE_FONT_SP * it).roundToInt()} sp" },
                )
            }
            RowDivider()
            SwitchRow("Tránh che phụ đề", ProfileIcons.sources, "Tự né vùng phụ đề phía dưới màn hình", DanmakuPrefs.avoidSubtitle) {
                DanmakuPrefs.avoidSubtitle = it
            }
        }
        Note(message)
    }
    if (confirmAdult) GlassConfirm(
        onDismissRequest = { confirmAdult = false },
        title = "Hiện nguồn 18+?",
        message = "Chỉ dành cho người đủ 18 tuổi. Bật để hiển thị plugin, kênh và truyện 18+ bạn đã cài; có thể tắt bất cứ lúc nào.",
        confirmText = "Tôi đã đủ 18 tuổi",
        onConfirm = { ia.cms.adultUnlocked = true; confirmAdult = false; message = "Đã bật nguồn 18+" },
    )
}

@Composable
private fun PreferencePillRow(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    val c = IdjThemeColors
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        labels.forEachIndexed { idx, label ->
            val on = idx == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (on) c.accentSoft else c.glass)
                    .border(
                        width = if (on) 1.dp else 0.6.dp,
                        color = if (on) c.accent.copy(alpha = 0.65f) else c.hairline,
                        shape = RoundedCornerShape(10.dp),
                    )
                    .clickable { if (!on) onSelect(idx) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    color = if (on) c.accent else c.secondary,
                    fontSize = 12.sp,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                )
            }
        }
    }
}
