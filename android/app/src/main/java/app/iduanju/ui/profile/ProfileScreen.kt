package app.iduanju.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.iduanju.IdjApp
import app.iduanju.data.WatchProgress
import app.iduanju.ui.LocalNavigate
import app.iduanju.ui.components.*
import app.iduanju.ui.home.rootBottomInset
import app.iduanju.ui.theme.IdjDarkColors
import app.iduanju.ui.theme.IdjThemeColors
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import app.iduanju.data.AppBackup
import app.iduanju.ui.Routes
import app.iduanju.ui.library.FavoriteManageCell
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private class FavoriteItem(val sid: String, val title: String, val cover: String)

/**
 * iOS ProfileView: 我的 · 红果账号 · 继续观看 · 我的收藏 (long-press delete + 管理), then grouped link rows —
 * (观看历史 / 剧星榜 / 我的收藏) (Telegram 频道 / 漫画 / 小说 / 下载管理) (数据备份与迁移: WebDAV / 导出 / 恢复)
 * (外观) (片源管理 / 插件 / 开源许可 / 检查更新) (maintenance), footer.
 */
@Composable
fun ProfileScreen(onOpenDetail: (String) -> Unit = {}) {
    val c = IdjThemeColors
    val ia = IdjApp.instance
    val lib = ia.library
    val go = LocalNavigate.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var loginPluginId by remember { mutableStateOf<String?>(null) }
    var confirmLogoutPlugin by remember { mutableStateOf<Pair<String, String>?>(null) }
    var backupBusy by remember { mutableStateOf(false) }
    // Most rows sit far above the footer that shows the outcome, so it is also announced as a toast.
    val notify: (String) -> Unit = { message = it; GlassToast.show(it, long = true) }

    val exportBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri == null || backupBusy) return@rememberLauncherForActivityResult
        backupBusy = true
        scope.launch {
            runCatching {
                val bytes = AppBackup.createBackupData(ctx)
                withContext(Dispatchers.IO) {
                    ctx.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("Không thể ghi tệp đích")
                }
                val kb = maxOf(1, bytes.size / 1024)
                "Đã xuất sao lưu đầy đủ ($kb KB)"
            }.onSuccess(notify).onFailure { notify("Xuất thất bại: ${it.message ?: "Lỗi không rõ"}") }
            backupBusy = false
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null || backupBusy) return@rememberLauncherForActivityResult
        backupBusy = true
        scope.launch {
            runCatching {
                val bytes = withContext(Dispatchers.IO) {
                    ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Không thể đọc tệp sao lưu")
                }
                AppBackup.restore(ctx, bytes).toastText
            }.onSuccess(notify).onFailure { notify("Khôi phục thất bại: ${it.message ?: "Tệp không hợp lệ"}") }
            backupBusy = false
        }
    }

    val loginPlugins by remember {
        derivedStateOf {
            val adult = ia.cms.adultUnlocked
            // Music plugin logins live inside 「听歌 / 音乐与音源设置」, not stacked on the Profile header.
            ia.plugins.visible(adult).filter { it.type != "music" && ia.plugins.manifest(it.id)?.login == true }
        }
    }
    LaunchedEffect(loginPlugins.map { it.id }) {
        for (p in loginPlugins) {
            if (ia.pluginAccounts.isLoggedIn(p.id)) {
                ia.pluginAccounts.refreshProfile(p.id, pullAfter = false)
            }
        }
    }

    val watching by remember { derivedStateOf { lib.continueWatching.take(10) } }
    val favorites by remember {
        derivedStateOf { lib.favorites.entries.sortedByDescending { it.value.third }.take(6).map { FavoriteItem(it.key, it.value.first, it.value.second) } }
    }
    val ver = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "" }
    val metrics = LocalLayoutMetrics.current
    val cols = metrics.posterCols

    val favoritesBlock: @Composable (Int) -> Unit = { favCols ->
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Yêu thích", color = c.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).semantics { heading() })
                Text(
                    if (lib.favorites.isEmpty()) "Tất cả 0" else "Quản lý · ${lib.favorites.size}",
                    color = c.secondary,
                    fontSize = 14.sp,
                    modifier = Modifier.pressClick { go("library/favorites") },
                )
            }
            if (favorites.isEmpty()) Text("Nhấn ♥ ở trang chi tiết hoặc trình phát · Nhấn giữ thẻ để xóa", color = c.secondary, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 16.dp))
            else Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                favorites.chunked(favCols).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { f ->
                            FavoriteManageCell(
                                title = f.title,
                                cover = f.cover,
                                modifier = Modifier.weight(1f),
                                onOpenDetail = { onOpenDetail(f.sid) },
                                onPlay = {
                                    val ep = lib.progress(f.sid)?.episodeNumber ?: 1
                                    go(Routes.player(f.sid, ep))
                                },
                                onRemove = {
                                    lib.removeFavorite(f.sid)
                                    notify("Đã bỏ khỏi Yêu thích")
                                },
                            )
                        }
                        repeat(favCols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }

    val libraryGroupBlock: @Composable () -> Unit = {
        GroupItem {
            LinkRow("Lịch sử xem", ProfileIcons.history, trailing = lib.history.size.takeIf { it > 0 }?.toString()) { go("library/history") }
            RowDivider()
            LinkRow("BXH Diễn viên", ProfileIcons.star) { go("actorRank") }
            RowDivider()
            LinkRow("Yêu thích", ProfileIcons.heart, trailing = "${lib.favorites.size}") { go("library/favorites") }
        }
    }

    val contentGroupBlock: @Composable () -> Unit = {
        GroupItem {
            LinkRow("Kênh Telegram", ProfileIcons.telegram, trailing = "${ia.tg.visible(ia.cms.adultUnlocked).size} kênh") { go("home/channels") }
            RowDivider()
            LinkRow("Truyện tranh", ProfileIcons.manga, trailing = ia.manga.favorites.size.takeIf { it > 0 }?.let { "Thích $it" }) { go("home/manga") }
            RowDivider()
            LinkRow("Tiểu thuyết", ProfileIcons.manga, sub = "TXT, nguồn đọc, tìm kiếm & khám phá") { go("novel") }
            RowDivider()
            val loggedMusic = ia.musicStore.sourcePrefs.count { !it.customCookie.isNullOrBlank() }
            val totalMusicSrc = ia.musicStore.enabledOnlineSources.size + ia.musicStore.nasConfigs.size
            LinkRow(
                "Nhạc & Nguồn âm thanh",
                Icons.Filled.MusicNote,
                sub = "Đăng nhập tài khoản, ưu tiên nguồn, NAS & bộ nhớ đệm",
                trailing = if (loggedMusic > 0) "Đã đ.nhập $loggedMusic · $totalMusicSrc nguồn" else "$totalMusicSrc nguồn",
            ) { go("music/settings") }
            RowDivider()
            LinkRow("Quản lý tải xuống", ProfileIcons.download, trailing = "Chưa hỗ trợ") { notify("Bản Android chưa hỗ trợ tải ngoại tuyến") }
        }
    }

    val backupGroupBlock: @Composable () -> Unit = {
        GroupItem("Sao lưu & Di chuyển") {
            LinkRow(
                "Đồng bộ WebDAV",
                ProfileIcons.cloud,
                trailing = ia.webdav.statusBadge ?: "Chưa cấu hình",
                sub = "Gộp 2 chiều tiến độ, yêu thích & plugin giữa iOS / Android",
            ) { go("webdav") }
            RowDivider()
            LinkRow(
                if (backupBusy) "Đang xử lý sao lưu…" else "Xuất toàn bộ sao lưu (.idjbackup)",
                ProfileIcons.backup,
                sub = "Đóng gói plugin, nguồn CMS, TVBox, tiến độ, yêu thích & nguồn truyện",
            ) {
                if (!backupBusy) {
                    val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                    exportBackupLauncher.launch("iDuanJu-backup-$stamp.${AppBackup.FILE_EXTENSION}")
                }
            }
            RowDivider()
            LinkRow(
                "Khôi phục từ tệp sao lưu",
                ProfileIcons.restore,
                sub = "Gộp thông minh, không ghi đè tiến độ mới hơn trên máy",
            ) {
                if (!backupBusy) importBackupLauncher.launch(arrayOf("*/*"))
            }
        }
    }

    val manageGroupBlock: @Composable () -> Unit = {
        GroupItem {
            val adult = ia.cms.adultUnlocked
            val n = ia.plugins.plugins.count { !it.adult || adult } + if (ia.settings.enableCMS) ia.cms.sites.count { !it.adult || adult } else 0
            LinkRow("Quản lý nguồn", ProfileIcons.sources, trailing = if (n > 0) "$n nguồn" else "Theo plugin") { go("sources") }
            RowDivider()
            LinkRow("Plugin", ProfileIcons.plugin, trailing = n.takeIf { it > 0 }?.let { "$it cái" }) { go("plugins") }
            RowDivider()
            LinkRow(
                "Bộ lọc từ khóa",
                ProfileIcons.sources,
                sub = "Tự quản lý danh sách lọc nội dung nhạy cảm, áp dụng ngay",
                trailing = if (ia.contentFilter.isDefault) "Mặc định" else "Tùy chỉnh",
            ) { go("content-filter") }
            RowDivider()
            LinkRow("Giấy phép nguồn mở", ProfileIcons.license) { go("licenses") }
            RowDivider()
            val up = ia.updater
            LinkRow("Kiểm tra cập nhật", ProfileIcons.update, trailing = if (up.checking) "Đang kiểm tra…" else up.currentVersion.joinToString(".")) {
                scope.launch { up.manualCheck()?.let(notify) }
            }
        }
    }

    val maintenanceGroupBlock: @Composable () -> Unit = {
        GroupItem {
            ActRow("Tải lại runtime Plugin", ProfileIcons.reset, scope, notify) {
                withContext(Dispatchers.IO) { ia.plugins.reloadFromDisk() }
                "Đã tải lại toàn bộ runtime plugin"
            }
            RowDivider()
            ActRow("Xóa bộ nhớ đệm ảnh bìa", ProfileIcons.photos, scope, notify) {
                coil.Coil.imageLoader(ctx).let { l -> l.memoryCache?.clear(); withContext(Dispatchers.IO) { l.diskCache?.clear() } }; "Đã xóa bộ nhớ đệm ảnh bìa"
            }
            RowDivider()
            ActRow("Xóa bộ nhớ đệm phát", ProfileIcons.trash, scope, notify) { withContext(Dispatchers.IO) { java.io.File(ctx.cacheDir, "hg-play").deleteRecursively() }; "Đã xóa bộ nhớ đệm phát" }
        }
    }

    val footerBlock: @Composable () -> Unit = {
        Text(
            message ?: "Mọi dữ liệu kết nối trực tiếp máy chủ nguồn; lịch sử và yêu thích chỉ lưu trên máy.\niDuanJu VN $ver",
            color = if (message != null) c.accent else c.secondary,
            fontSize = 12.sp,
            lineHeight = 18.sp,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }

    if (metrics.tier == SizeTier.Expanded) {
        Box(Modifier.fillMaxSize().background(c.bg).statusBarsPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 1240.dp).fillMaxSize().padding(top = 12.dp)) {
                Text(
                    "Tôi",
                    color = c.text,
                    fontWeight = FontWeight.Black,
                    fontSize = 32.sp,
                    modifier = Modifier.padding(horizontal = metrics.pagePadding).padding(bottom = 14.dp).semantics { heading() },
                )
                Row(
                    Modifier.fillMaxSize().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    LazyColumn(
                        Modifier.weight(0.42f).fillMaxHeight(),
                        contentPadding = PaddingValues(bottom = rootBottomInset() + 16.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        if (loginPlugins.isNotEmpty()) item("account", "account") {
                            PluginAccountsBlock(
                                plugins = loginPlugins,
                                onLogin = { loginPluginId = it },
                                onSync = { pid ->
                                    scope.launch {
                                        ia.pluginAccounts.syncAccount(pid, force = true)
                                        notify(ia.pluginAccounts.lastSyncNote[pid] ?: "Đồng bộ hoàn tất")
                                    }
                                },
                                onLogout = { pid, name -> confirmLogoutPlugin = pid to name },
                            )
                        }
                        if (watching.isNotEmpty()) item("watching", "shelf") {
                            ContinueShelf(watching, onOpenDetail, { go("library/history") }) { lib.removeProgress(it) }
                        }
                        item("favorites", "header") { favoritesBlock(3) }
                        item("library", "group") { libraryGroupBlock() }
                    }
                    LazyColumn(
                        Modifier.weight(0.58f).fillMaxHeight(),
                        contentPadding = PaddingValues(bottom = rootBottomInset() + 16.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        item("content", "group") { contentGroupBlock() }
                        item("backup", "group") { backupGroupBlock() }
                        item("look", "group") { GroupItem("Giao diện") { AppearanceRows() } }
                        item("manage", "group") { manageGroupBlock() }
                        item("maintenance", "group") { maintenanceGroupBlock() }
                        item("footer", "footer") { footerBlock() }
                    }
                }
            }
        }
    } else {
        Box(Modifier.fillMaxSize().background(c.bg).statusBarsPadding(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                Modifier.widthIn(max = if (metrics.tier == SizeTier.Medium) 740.dp else androidx.compose.ui.unit.Dp.Unspecified).fillMaxSize(),
                contentPadding = PaddingValues(top = 12.dp, bottom = rootBottomInset() + 12.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                item("title", "title") {
                    Text("Tôi", color = c.text, fontWeight = FontWeight.Black, fontSize = 32.sp, modifier = Modifier.padding(horizontal = 16.dp).semantics { heading() })
                }
                if (loginPlugins.isNotEmpty()) item("account", "account") {
                    PluginAccountsBlock(
                        plugins = loginPlugins,
                        onLogin = { loginPluginId = it },
                        onSync = { pid ->
                            scope.launch {
                                ia.pluginAccounts.syncAccount(pid, force = true)
                                notify(ia.pluginAccounts.lastSyncNote[pid] ?: "同步完成")
                            }
                        },
                        onLogout = { pid, name -> confirmLogoutPlugin = pid to name },
                    )
                }
                if (watching.isNotEmpty()) item("watching", "shelf") { ContinueShelf(watching, onOpenDetail, { go("library/history") }) { lib.removeProgress(it) } }
                item("favorites", "header") { favoritesBlock(cols) }
                item("library", "group") { libraryGroupBlock() }
                item("content", "group") { contentGroupBlock() }
                item("backup", "group") { backupGroupBlock() }
                item("look", "group") { GroupItem("外观") { AppearanceRows() } }
                item("manage", "group") { manageGroupBlock() }
                item("maintenance", "group") { maintenanceGroupBlock() }
                item("footer", "footer") { footerBlock() }
            }
        }
    }

    loginPluginId?.let { pid ->
        PluginLoginDialog(
            pluginId = pid,
            onDismiss = { loginPluginId = null },
            onLoggedIn = { name ->
                notify("Đã đăng nhập: $name")
                if (ia.plugins.manifest(pid)?.type == app.iduanju.core.plugin.PluginType.music) {
                    scope.launch { ia.musicStore.syncCloudPlaylists() }
                }
            },
        )
    }

    confirmLogoutPlugin?.let { (pid, pname) ->
        GlassConfirm(
            onDismissRequest = { confirmLogoutPlugin = null },
            title = "Đăng xuất «$pname»?",
            message = "Sau khi thoát sẽ ngừng đồng bộ lịch sử và yêu thích đám mây của plugin này, dữ liệu máy giữ nguyên.",
            confirmText = "Đăng xuất",
            destructive = true,
            onConfirm = {
                confirmLogoutPlugin = null
                scope.launch {
                    ia.pluginAccounts.logout(pid)
                    notify("Đã đăng xuất «$pname»")
                }
            },
        )
    }
}

/** [Group] with the page gutter. */
@Composable
private fun GroupItem(title: String? = null, rows: @Composable ColumnScope.() -> Unit) =
    Box(Modifier.padding(horizontal = 16.dp)) { Group(title, rows = rows) }

/** Generic account cards for every installed enabled plugin with `permissions.login: true`. */
@Composable
private fun PluginAccountsBlock(
    plugins: List<app.iduanju.plugin.PluginStore.Installed>,
    onLogin: (String) -> Unit,
    onSync: (String) -> Unit,
    onLogout: (String, String) -> Unit,
) {
    val c = IdjThemeColors
    val accounts = IdjApp.instance.pluginAccounts
    var expanded by remember { mutableStateOf(false) }
    val showList = plugins.size <= 1 || expanded
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (plugins.size > 1) {
            val logged = plugins.count { accounts.profile(it.id) != null }
            Row(
                Modifier.padding(horizontal = 16.dp).fillMaxWidth().dsCard(18.dp)
                    .rowClick(onClick = { expanded = !expanded }).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IconWell(Icons.Outlined.QrCodeScanner, 44.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Tài khoản Plugin nguồn", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (logged > 0) "Đã đăng nhập $logged/${plugins.size}, chạm để ${if (expanded) "thu gọn" else "quản lý"}"
                        else "Có thể đăng nhập ${plugins.size} tài khoản plugin, chạm để ${if (expanded) "thu gọn" else "mở"}",
                        color = c.secondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                GlassButton(if (expanded) "Thu gọn" else "Quản lý", tone = ButtonTone.Glass, size = ButtonSize.Small) { expanded = !expanded }
            }
        }
        if (showList) plugins.forEach { plugin ->
            val pid = plugin.id
            val prof = accounts.profile(pid)
            val syncNote = accounts.lastSyncNote[pid]
            val isSyncing = pid in accounts.syncing
            val supportsQr = accounts.supportsQrLogin(pid)
            Row(
                Modifier.padding(horizontal = 16.dp).fillMaxWidth().dsCard(18.dp)
                    .then(if (prof == null) Modifier.rowClick(onClick = { onLogin(pid) }) else Modifier).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (prof == null) IconWell(Icons.Outlined.QrCodeScanner, 44.dp)
                else Box(Modifier.size(44.dp).clip(CircleShape).background(c.accentSoft), contentAlignment = Alignment.Center) {
                    if (prof.avatarUrl.isNotEmpty()) AsyncImage(prof.avatarUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Text(prof.nickname.take(1), color = c.accent, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(prof?.nickname ?: "Đăng nhập ${plugin.name}", color = c.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (prof != null) Tag(plugin.name)
                    }
                    Text(
                        if (prof == null) (if (supportsQr) "Quét mã kết nối để đồng bộ tiến độ & yêu thích" else "Đăng nhập để đồng bộ lịch sử đám mây")
                        else (syncNote ?: prof.subtitle.ifEmpty { "Đã kết nối, tự đồng bộ tiến độ & yêu thích" }),
                        color = c.secondary, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (prof == null) {
                    GlassButton(if (supportsQr) "Quét mã" else "Đăng nhập", size = ButtonSize.Small, onClick = { onLogin(pid) })
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GlassButton(if (isSyncing) "Đang đồng bộ" else "Đồng bộ", tone = ButtonTone.Glass, size = ButtonSize.Small, enabled = !isSyncing) { onSync(pid) }
                        GlassButton("Đăng xuất", tone = ButtonTone.Glass, size = ButtonSize.Small) { onLogout(pid, plugin.name) }
                    }
                }
            }
        }
    }
}

/** iOS `ContinueRow`: 112×150 covers with the resume label and progress on the poster; long press deletes the record. */
@Composable
private fun ContinueShelf(list: List<WatchProgress>, onOpen: (String) -> Unit, onAll: () -> Unit, onRemove: (String) -> Unit) {
    val c = IdjThemeColors
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Xem tiếp", color = c.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).semantics { heading() })
            Text("Tất cả", color = c.secondary, fontSize = 15.sp, modifier = Modifier.pressClick(onClick = onAll))
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(list, key = { it.seriesId }, contentType = { "watching" }) { p -> ContinueCover(p, onOpen, onRemove, Modifier.animateItem()) }
        }
    }
}

private val CoverScrim = Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(0.7f))

@Composable
private fun ContinueCover(p: WatchProgress, onOpen: (String) -> Unit, onRemove: (String) -> Unit, modifier: Modifier) {
    val c = IdjThemeColors
    var menu by remember { mutableStateOf(false) }
    Box(modifier.width(112.dp)) {
        Column(Modifier.pressLongClick(label = "${p.title}, ${p.resumeLabel}", longLabel = "Xóa lịch sử xem", onLongClick = { menu = true }) { onOpen(p.seriesId) },
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(112.dp, 150.dp).clip(PosterShape).background(c.glass)) {
                AsyncImage(p.cover, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Box(Modifier.matchParentSize().background(CoverScrim))
                Column(Modifier.align(Alignment.BottomCenter).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(p.resumeLabel, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    GlassProgressBar({ p.fraction }, height = 3.dp, colors = IdjDarkColors)
                }
            }
            Text(p.title, color = c.text, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        GlassMenu(menu, { menu = false }) {
            GlassMenuItem("Xóa lịch sử xem", icon = Icons.Outlined.Delete, destructive = true) { menu = false; onRemove(p.seriesId) }
        }
    }
}

/** Plain library cell: 3:4 cover + one title line. */
@Composable
internal fun CoverCell(title: String, cover: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = IdjThemeColors
    Column(modifier.pressClick(0.97f, label = title, onClick = onClick), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.75f).clip(PosterShape).background(c.glass)) {
            AsyncImage(cover, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Text(title, color = c.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** 玻璃质感 + 通透度 + 电视端模式切换; its own scope so dragging the slider recomposes only these rows. */
@Composable
private fun AppearanceRows() {
    val c = IdjThemeColors
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Column(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Hiệu ứng kính", color = c.text, fontSize = 16.sp)
            SegmentedTabs(GlassStyle.entries, GlassStylePref.style, { it.label }, { GlassStylePref.update(it) })
            if (GlassStylePref.style == GlassStyle.LIQUID) {
                val strength = GlassStylePref.strength
                Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Độ trong suốt", color = c.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Text("${(strength * 100).roundToInt()}%", color = c.secondary, fontSize = 13.sp)
                }
                GlassSlider(strength, { GlassStylePref.updateStrength(it) }, Modifier.testTag("profile.glass.strength"),
                    label = "Độ trong suốt", valueText = { "${(it * 100).roundToInt()}%" })
            }
        }
        RowDivider()
        LinkRow(
            "Chuyển sang giao diện TV",
            Icons.Outlined.LiveTv,
            sub = "Màn hình ngang chữ lớn tương phản cao, hỗ trợ điều khiển TV",
        ) {
            app.iduanju.ui.tv.TvModePrefs.switchToTvUi(ctx)
        }
    }
}

/** Maintenance row: runs [work] and reports its message in the footer. */
@Composable
private fun ActRow(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, scope: kotlinx.coroutines.CoroutineScope,
    onDone: (String) -> Unit, work: suspend () -> String) =
LinkRow(title, icon) { scope.launch { onDone(runCatching { work() }.getOrElse { it.message ?: "Thất bại" }) } }
