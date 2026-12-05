package app.iduanju.tvbox

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.iduanju.IdjApp
import app.iduanju.core.tvbox.DepotRecord
import app.iduanju.core.tvbox.SiteKind
import app.iduanju.core.tvbox.TVBoxDepotEntry
import app.iduanju.core.tvbox.TVBoxNet
import app.iduanju.core.tvbox.TVBoxUrl
import app.iduanju.core.tvbox.Trust
import app.iduanju.core.util.ProviderException
import app.iduanju.tvbox.runtime.PyRuntime
import app.iduanju.ui.components.BackButton
import app.iduanju.ui.components.CapsuleButton
import app.iduanju.ui.components.ChipRow
import app.iduanju.ui.components.DSNavBar
import app.iduanju.ui.components.DSPage
import app.iduanju.ui.components.DSStatus
import app.iduanju.ui.components.MiniButton
import app.iduanju.ui.components.PillButton
import app.iduanju.ui.components.PillTone
import app.iduanju.ui.components.StatusTone
import app.iduanju.ui.theme.IdjThemeColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Extra air above a section; rows inside a list stay close together. */
private val Section = Modifier.padding(top = 12.dp)

private class DepotPick(val depot: DepotRecord, /** The persisted depot entries belong to (nested lists are not kept). */ val owner: DepotRecord, val nested: Boolean)

/** TVBox 配置: import, configs and depots, trust, sites and live sources of the active config, network policy, LAN bridge. */
@Composable
fun TVBoxConfigScreen(onBack: () -> Unit) {
    val c = IdjThemeColors
    val store = IdjApp.instance.tvbox
    val ctx = LocalContext.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val repo = store.activeRepo
    var url by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var pasting by remember { mutableStateOf(false) }
    var addingManual by remember { mutableStateOf(false) }
    var depot by remember { mutableStateOf<DepotPick?>(null) }
    var asking by remember { mutableStateOf<TVBoxRepo?>(null) }
    var menu by remember { mutableStateOf<TVBoxRepo?>(null) }
    var renaming by remember { mutableStateOf<TVBoxRepo?>(null) }
    var removing by remember { mutableStateOf<TVBoxRepo?>(null) }
    var choosing by remember { mutableStateOf<String?>(null) } // parse | doh
    var confirmAllowJar by remember { mutableStateOf(false) }
    var sandboxBytes by remember { mutableStateOf(0L) }
    var tab by remember { mutableStateOf("Nguồn VOD") }
    val settings = IdjApp.instance.settings
    LaunchedEffect(store.repos.size, settings.allowTVBoxJar) {
        sandboxBytes = store.jarSandboxBytes()
    }
    var query by remember { mutableStateOf("") }
    val adult = IdjApp.instance.cms.adultUnlocked
    val shown = remember(repo?.sites, adult, query) {
        val q = query.trim()
        repo?.sites.orEmpty().filter { (adult || !it.site.adult) && !it.site.hide && (q.isEmpty() || it.site.name.contains(q, true) || it.site.api.contains(q, true)) }
    }

    fun run(what: String, work: suspend () -> ImportResult, owner: DepotRecord? = null) {
        if (busy != null) return
        busy = what
        notice = null
        scope.launch {
            try {
                when (val r = work()) {
                    is ImportResult.Imported -> {
                        url = ""; pasting = false; addingManual = false; depot = null
                        notice = "Đã nhập «${r.repo.name}»: ${r.repo.sites.size} nguồn · ${r.repo.lives.size} kênh trực tiếp" to false
                        if (r.repo.needsTrust) asking = r.repo
                    }
                    is ImportResult.Depot -> { url = ""; pasting = false; depot = DepotPick(r.depot, owner ?: r.depot, r.nested) }
                    is ImportResult.Attachment -> { pasting = false; notice = "Đã lưu ${r.name}, cấu hình cục bộ có thể trỏ tới ./${r.name}" to false }
                }
            } catch (e: CancellationException) { throw e } catch (e: Exception) { notice = errorText(e) to true } finally { busy = null }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) run("Đang đọc tệp…", { val (name, bytes) = withContext(Dispatchers.IO) { readFile(ctx, uri) }; store.importLocal(bytes, name) })
    }
    var pendingLanImportUrl by remember { mutableStateOf<String?>(null) }
    val localNetPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
        val target = pendingLanImportUrl
        pendingLanImportUrl = null
        if (!target.isNullOrBlank()) {
            run("Đang tải cấu hình…", { store.importUrl(target) })
        }
    }

    DSPage {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            DSNavBar("Cấu hình TVBox", leading = { BackButton(onClick = onBack) })
            LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = PaddingValues(top = 8.dp, bottom = 48.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item(key = "import") {
                    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val submit = {
                            val trimmed = url.trim()
                            if (trimmed.isNotEmpty()) {
                                focus.clearFocus()
                                if (LanNetworkBinding.shouldRequestLocalNetworkPermission(ctx, trimmed)) {
                                    pendingLanImportUrl = trimmed
                                    localNetPermissionLauncher.launch(LanNetworkBinding.PERMISSION_ACCESS_LOCAL_NETWORK)
                                } else {
                                    run("Đang tải cấu hình…", { store.importUrl(trimmed) })
                                }
                            }
                        }
                        TvField(url, { url = it }, "URL cấu hình, kho đa nguồn hoặc danh sách kênh", icon = Icons.Rounded.Link, ime = ImeAction.Go, keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri), onAction = submit) {
                            PillButton(if (busy != null) "…" else "Nhập", small = true, enabled = busy == null && url.isNotBlank(), onClick = submit)
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CapsuleButton("Dán nội dung", Icons.Rounded.ContentPaste) { pasting = true }
                            CapsuleButton("Tệp cục bộ", Icons.Rounded.Description) { picker.launch(arrayOf("*/*")) }
                            CapsuleButton("Thêm nguồn", Icons.Rounded.Add) { addingManual = true }
                        }
                        busy?.let { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { TvSpinner(14); Text(it, color = c.secondary, fontSize = 13.sp) } }
                        notice?.let { (text, bad) -> Text(text, color = if (bad) c.accentWarm else c.secondary, fontSize = 13.sp, lineHeight = 19.sp) }
                    }
                }
                if (store.state.depots.isNotEmpty()) item(key = "depots") {
                    TvGroup("Kho đa nguồn", modifier = Section) {
                        store.state.depots.forEachIndexed { i, d ->
                            if (i > 0) TvDivider()
                            TvRow(d.name, "${d.entries.size} cấu hình · ${TVBoxUrl.host(d.url)}", onClick = { depot = DepotPick(d, d, false) }) {
                                MiniButton("Cập nhật") { run("Đang cập nhật kho…", { store.importUrl(d.url, name = d.name) }) }
                                if (store.repos.none { it.record.depot == d.id }) MiniButton("Gỡ") { store.removeDepot(d.id) }
                            }
                        }
                    }
                }
                if (store.repos.isNotEmpty()) item(key = "repos") {
                    TvGroup("Cấu hình", "Chạm để chuyển; nhấn thêm để làm mới, đổi tên, tin cậy hoặc xóa.", Section) {
                        store.repos.forEachIndexed { i, r ->
                            if (i > 0) TvDivider()
                            TvRow(r.name, r.error ?: "${r.sites.size} nguồn · ${r.lives.size} kênh · ${date(r.record.updatedAt)}", selected = r.id == repo?.id, warn = r.error != null, onClick = { store.select(r.id) }) {
                                if (r.config.hasCode) DSStatus(if (r.trusted) "Tin cậy" else "Chưa tin cậy", if (r.trusted) StatusTone.Ok else StatusTone.Warn)
                                Icon(Icons.Rounded.MoreHoriz, "Thêm", Modifier.size(32.dp).clip(CircleShape).clickable { menu = r }.padding(6.dp), tint = c.secondary)
                            }
                        }
                    }
                } else if (store.loaded) item(key = "none") { TvEmpty("Chưa có cấu hình", "Hỗ trợ văn bản thuần, mã hóa Base64 / AES, kho đa nguồn, HTTP & IP.") }

                if (repo != null) {
                    if (repo.config.notice.isNotBlank()) item(key = "notice") { TvGroup("Thông báo", modifier = Section) { Text(repo.config.notice, color = c.secondary, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(14.dp)) } }
                    item(key = "active") {
                        TvGroup("Đang dùng · ${repo.name}", modifier = Section) {
                            if (repo.config.hasCode) {
                                TvRow("Tin cậy cấu hình này", if (PyRuntime.INCLUDED || repo.sites.none { it.site.kind == SiteKind.Py }) "Cho phép chạy các nguồn JAR / JS / Python trong cấu hình" else "Cho phép chạy JAR / JS (bản này chưa gồm Python runtime)") {
                                    TvSwitch(repo.trusted, "Tin cậy cấu hình này") { on -> if (on) asking = repo else store.setTrust(repo.id, Trust.Denied) }
                                }
                                TvDivider()
                            }
                            TvRow("Trình phân tích mặc định", repo.record.parse.ifEmpty { if (repo.config.parses.isEmpty()) "Không có bộ phân tích, dùng bắt link web" else "Tự động (Siêu phân tích)" }, onClick = if (repo.config.parses.isEmpty()) null else ({ choosing = "parse" }))
                        }
                    }
                    item(key = "tabs") {
                        Column(Section.padding(bottom = 2.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            ChipRow(listOf("Nguồn VOD", "Truyền hình"), tab, { if (it == "Nguồn VOD") "Nguồn VOD ${repo.sites.size}" else "Truyền hình ${repo.lives.size}" }, { tab = it })
                            if (tab == "Nguồn VOD" && repo.sites.isNotEmpty()) Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TvSearchField(query, { query = it }, "Tìm nguồn", Modifier.weight(1f))
                                CapsuleButton(if (store.testing) "Dừng" else "Đo tốc độ", Icons.Rounded.Speed) {
                                    if (store.testing) store.stopSpeedTest() else store.testSpeed(store.visibleSites(repo, IdjApp.instance.cms.adultUnlocked).filter { !it.site.kind.isCode || repo.trusted }.map { it.uid })
                                }
                            }
                        }
                    }
                    if (tab == "Nguồn VOD") {
                        items(shown, key = { "s" + it.uid }, contentType = { "site" }) { s ->
                            Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.card)) {
                                TvRow(s.site.name, s.site.api, leading = { KindBadge(s.site.kind) }) {
                                    store.latency[s.uid]?.let { ms -> DSStatus(if (ms < 0) "Lỗi" else "$ms ms", if (ms < 0) StatusTone.Muted else if (ms < 1500) StatusTone.Ok else StatusTone.Warn) }
                                    TvSwitch(repo.enabled(s.uid), s.site.name) { store.setEnabled(repo.id, s.uid, it) }
                                }
                            }
                        }
                    } else items(repo.lives, key = { "l" + it.uid }, contentType = { "live" }) { l ->
                        Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.card)) {
                            TvRow(l.live.name, l.live.url.ifEmpty { l.live.api.ifEmpty { "Tích hợp" } }, leading = { l.live.kind?.let { KindBadge(it) } }) { TvSwitch(repo.enabled(l.uid), l.live.name) { store.setEnabled(repo.id, l.uid, it) } }
                        }
                    }
                }
                item(key = "net") {
                    TvGroup("Mạng", "Mặc định chỉ truy cập địa chỉ công cộng; cấu hình từ mạng LAN có thể truy cập nguồn LAN.", Section) {
                        TvRow("Cho phép truy cập mạng LAN", "Cần bật nếu dùng NAS hoặc nguồn phát nội bộ") { TvSwitch(store.state.allowLan, "Cho phép truy cập mạng LAN") { store.setAllowLan(it) } }
                        TvDivider()
                        TvRow("DNS bảo mật", store.state.doh.ifEmpty { "Mặc định hệ thống" }, onClick = { choosing = "doh" })
                    }
                }
                item(key = "security") {
                    val sizeText = if (sandboxBytes <= 0L) "Đã sạch" else String.format(Locale.US, "%.1f MB", sandboxBytes / (1024.0 * 1024.0))
                    TvGroup(
                        "Bảo mật & Cô lập (.so / rác)",
                        "Mọi đọc ghi tệp của TVBox JAR bị khóa trong hộp cát riêng; tự dọn khi tắt hoặc xóa cấu hình.",
                        Section,
                    ) {
                        TvRow("Cho phép chạy mã TVBox JAR", "Mặc định tắt; chỉ ảnh hưởng nguồn JAR, không ảnh hưởng JS và truyền hình") {
                            TvSwitch(settings.allowTVBoxJar, "Cho phép chạy mã TVBox JAR") { on ->
                                if (on) confirmAllowJar = true else {
                                    settings.updateAllowTVBoxJar(false)
                                    store.unloadJars()
                                    notice = "Đã tắt chạy JAR và gỡ JAR hiện tại" to false
                                }
                            }
                        }
                        if (settings.allowTVBoxJar) {
                            TvDivider()
                            TvRow("Chặn JAR chứa thư viện .so", "Từ chối tải JAR nếu phát hiện tệp nhị phân .so / ELF") {
                                TvSwitch(settings.blockTVBoxJarSo, "Chặn JAR chứa thư viện .so") { settings.updateBlockTVBoxJarSo(it) }
                            }
                        }
                        TvDivider()
                        TvRow(
                            "Dọn hộp cát TVBox & tàn dư .so",
                            "Đang dùng $sizeText · Quét sạch rác Android/data và .so cũ",
                            onClick = {
                                scope.launch {
                                    val report = store.purgeJarSandboxAndResidue()
                                    sandboxBytes = store.jarSandboxBytes()
                                    val mb = String.format(Locale.US, "%.1f", report.freedBytes / (1024.0 * 1024.0))
                                    notice = if (report.deletedFiles > 0) "Đã dọn ${report.deletedFiles} tệp tàn dư (giải phóng $mb MB)" to false else "Hộp cát đã sạch, không cần dọn" to false
                                }
                            },
                        )
                    }
                }
                item(key = "bridge") { BridgeGroup(store) }
            }
        }
    }

    if (pasting) {
        var text by remember { mutableStateOf("") }
        TvDialog("Dán nội dung", if (busy != null) "Đang phân tích…" else "Nhập", { run("Đang phân tích…", { store.importText(text) }) }, { pasting = false }, enabled = busy == null && text.isNotBlank()) {
            TvField(text, { text = it }, "JSON cấu hình, danh sách kênh M3U / TXT hoặc URL", singleLine = false, minHeight = 140, modifier = Modifier.heightIn(max = 280.dp))
            notice?.takeIf { it.second }?.let { Text(it.first, color = c.accentWarm, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)) }
        }
    }
    if (addingManual) {
        var siteName by remember { mutableStateOf("") }
        var siteApi by remember { mutableStateOf("") }
        var siteAdult by remember { mutableStateOf(false) }
        val ready = busy == null && siteApi.isNotBlank()
        TvDialog("Thêm thủ công nguồn CMS", if (busy != null) "Đang lưu…" else "Thêm", { run("Đang lưu…", { store.addManualSite(siteName, siteApi, adult && siteAdult) }) }, { addingManual = false }, enabled = ready) {
            TvField(siteName, { siteName = it }, "Tên nguồn (có thể trống)")
            Spacer(Modifier.height(10.dp))
            TvField(siteApi, { siteApi = it }, "API http(s)://…/api.php/provide/vod/", keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri), ime = ImeAction.Done, onAction = { if (ready) run("Đang lưu…", { store.addManualSite(siteName, siteApi, adult && siteAdult) }) })
            if (adult) {
                Spacer(Modifier.height(8.dp))
                TvRow("Nguồn 18+ (chỉ hiện sau khi mở khóa)") { TvSwitch(siteAdult, "Nguồn 18+") { siteAdult = it } }
            }
            TvText("Hỗ trợ http / https / IP & mạng LAN, tự đưa vào «Cấu hình tự tạo».")
            notice?.takeIf { it.second }?.let { Text(it.first, color = c.accentWarm, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
        }
    }
    depot?.let { pick ->
        TvSheet(pick.depot.name, { depot = null }) {
            busy?.let { Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { TvSpinner(14); Text(it, color = c.secondary, fontSize = 13.sp) } }
            notice?.takeIf { it.second }?.let { Text(it.first, color = c.accentWarm, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) }
            LazyColumn(Modifier.weight(1f, fill = false)) {
                items(pick.depot.entries, key = { it.url }) { e: TVBoxDepotEntry ->
                    TvRow(e.name, e.url, selected = repo?.record?.url == e.url, onClick = { run("Đang tải «${e.name}»…", { store.openDepot(pick.owner, e, pick.nested) }, pick.owner) })
                }
            }
        }
    }
    asking?.let { r -> TrustDialog(r, { ok -> asking = null; store.setTrust(r.id, if (ok) Trust.Trusted else Trust.Denied) }, { asking = null; if (r.record.trust == Trust.Ask) store.setTrust(r.id, Trust.Denied) }) }
    menu?.let { r ->
        TvSheet(r.name, { menu = null }) {
            if (r.record.url.isNotEmpty()) TvRow("Làm mới", "Tải lại cấu hình và cập nhật bộ nhớ đệm nguồn", leading = { Icon(Icons.Rounded.Refresh, null, Modifier.size(20.dp), tint = c.secondary) }, onClick = { menu = null; run("Đang làm mới…", { store.refresh(r.id) }) })
            TvRow("Đổi tên", onClick = { menu = null; renaming = r })
            if (r.config.hasCode) TvRow(if (r.trusted) "Bỏ tin cậy" else "Tin cậy", if (r.trusted) "Các nguồn mã trong cấu hình sẽ ngừng chạy" else null, onClick = { menu = null; if (r.trusted) store.setTrust(r.id, Trust.Denied) else asking = r })
            if (r.record.url.isNotEmpty()) TvRow("Địa chỉ", r.record.url)
            TvRow("Xóa", warn = true, onClick = { menu = null; removing = r })
        }
    }
    renaming?.let { r ->
        var name by remember(r.id) { mutableStateOf(r.name) }
        TvDialog("Đổi tên", "Lưu", { store.rename(r.id, name); renaming = null }, { renaming = null }, enabled = name.isNotBlank()) { TvField(name, { name = it }, "Tên cấu hình", onAction = { store.rename(r.id, name); renaming = null }) }
    }
    removing?.let { r -> TvDialog("Xóa «${r.name}»?", "Xóa", { store.remove(r.id); removing = null }, { removing = null }, tone = PillTone.Ink) { TvText("Nguồn phim, kênh trực tiếp và bộ nhớ đệm sẽ bị xóa; lịch sử xem giữ nguyên.") } }
    if (confirmAllowJar) {
        TvDialog(
            "Cho phép chạy TVBox JAR?",
            "Vẫn bật",
            { settings.updateAllowTVBoxJar(true); confirmAllowJar = false; notice = "Đã bật chế độ chạy JAR cô lập" to false },
            { confirmAllowJar = false },
            tone = PillTone.Ink,
        ) {
            TvText("TVBox JAR là mã DEX gốc. Ứng dụng sẽ cô lập tệp đọc ghi trong thư mục riêng và mặc định chặn JAR chứa thư viện .so, nhưng vẫn chỉ nên dùng nguồn đáng tin cậy.")
        }
    }
    when (choosing) {
        "parse" -> repo?.let { r ->
            TvSheet("Trình phân tích mặc định", { choosing = null }) {
                LazyColumn(Modifier.weight(1f, fill = false)) {
                    item { TvRow("Tự động (Siêu phân tích)", "Phân tích JSON & bắt link web song song, dùng nguồn nhanh nhất", selected = r.record.parse.isEmpty(), onClick = { store.setParse(r.id, ""); choosing = null }) }
                    items(r.config.parses, key = { it.name }) { p -> TvRow(p.name, when (p.type) { 0 -> "Bắt link web"; 1 -> "JSON"; 2, 3 -> "Mở rộng JAR"; else -> "Siêu phân tích" }, selected = r.record.parse == p.name, onClick = { store.setParse(r.id, p.name); choosing = null }) }
                }
            }
        }
        "doh" -> TvSheet("DNS bảo mật", { choosing = null }) {
            TvRow("Mặc định hệ thống", selected = store.state.doh.isEmpty(), onClick = { store.setDoh(""); choosing = null })
            store.dohOptions().forEach { d -> TvRow(d.name, d.url, selected = store.state.doh == d.name, onClick = { store.setDoh(d.name); choosing = null }) }
        }
    }
}

@Composable
private fun BridgeGroup(store: TVBoxStore) {
    val c = IdjThemeColors
    TvGroup("Cầu nối mạng LAN", "Cho phép iPhone / iPad cùng mạng LAN mượn thiết bị này chạy nguồn JAR đã tin cậy; yêu cầu mã ghép nối.", Section) {
        TvRow("Bật cầu nối", store.bridgeError ?: store.bridgeAddress?.let { "Đang lắng nghe $it" }, warn = store.bridgeError != null) { TvSwitch(store.state.bridgeOn, "Bật cầu nối") { store.setBridge(it) } }
        if (store.state.bridgeOn) {
            TvDivider()
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Mã ghép nối", color = c.secondary, fontSize = 12.sp)
                    Text(store.state.bridgeCode, color = c.text, fontSize = 24.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                MiniButton("Đổi mã") { store.renewBridgeCode() }
            }
        }
    }
}

private fun date(at: Long) = if (at <= 0) "Chưa cập nhật" else SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(at))

private fun readFile(ctx: Context, uri: Uri): Pair<String, ByteArray> {
    val name = ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "config.json"
    val bytes = ctx.contentResolver.openInputStream(uri)?.use { TVBoxNet.capped(it, 48 shl 20) } ?: throw ProviderException.invalid("Không thể đọc tệp")
    return name to bytes
}
