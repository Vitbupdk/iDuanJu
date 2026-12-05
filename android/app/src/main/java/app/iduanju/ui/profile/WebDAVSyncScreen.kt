package app.iduanju.ui.profile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.iduanju.IdjApp
import app.iduanju.ui.components.*
import app.iduanju.ui.theme.IdjThemeColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 我的 → 数据备份与迁移 → WebDAV 多端同步 (1:1 parity with iOS WebDAVSyncView). */
@Composable
fun WebDAVSyncScreen(onBack: () -> Unit) {
    val c = IdjThemeColors
    val sync = IdjApp.instance.webdav
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    fun runAction(work: suspend () -> String) {
        scope.launch {
            runCatching { work() }
                .onSuccess { msg ->
                    message = msg
                    isError = false
                    GlassToast.show(msg, long = true)
                }
                .onFailure { e ->
                    val err = e.message ?: "Đồng bộ thất bại"
                    message = err
                    isError = true
                    GlassToast.show(err, long = true)
                }
        }
    }

    val statusDetail = remember(sync.busy, sync.lastStatus, sync.lastSyncAt) {
        when {
            sync.busy != null -> sync.busy!!
            sync.lastStatus != null -> {
                val at = sync.lastSyncAt
                if (at > 0L) {
                    val fmt = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(at))
                    "${sync.lastStatus} · $fmt"
                } else sync.lastStatus!!
            }
            else -> "Liên kết đa thiết bị iOS / Android: đồng bộ tiến độ xem, yêu thích, tủ truyện, truyện tranh, nhạc, đăng nhập & plugin."
        }
    }

    SettingsPage("Đồng bộ WebDAV", onBack) {
        // Status card
        Row(
            Modifier.fillMaxWidth().dsCard(20.dp).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconWell(if (sync.isConfigured) Icons.Outlined.CloudUpload else Icons.Outlined.CloudOff, 46.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    if (sync.isConfigured) "Đồng bộ gộp thông minh đa thiết bị" else "Chưa cấu hình WebDAV",
                    color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                )
                Text(
                    statusDetail,
                    color = c.secondary, fontSize = 12.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Group("Điền nhanh dịch vụ phổ biến") {
            LinkRow("Jianguoyun WebDAV", Icons.Outlined.Cloud, sub = "https://dav.jianguoyun.com/dav/") {
                sync.serverURL = "https://dav.jianguoyun.com/dav/"
                if (sync.remoteFolder.isBlank()) sync.remoteFolder = "iDuanJu"
                message = "Đã điền địa chỉ Jianguoyun, vui lòng nhập email đăng ký & mật khẩu ứng dụng"
                isError = false
                GlassToast.show(message!!)
            }
            RowDivider()
            LinkRow("Alist / OpenList / NAS", Icons.Outlined.Dns, sub = "Hỗ trợ mạng LAN http:// và Internet https://") {
                if (sync.serverURL.isBlank()) sync.serverURL = "https://your-nas.example.com/dav/"
                message = "Hãy đổi địa chỉ thành đường dẫn WebDAV gốc của bạn"
                isError = false
                GlassToast.show(message!!)
            }
        }

        Group(
            "Cấu hình máy chủ",
            footer = "Mật khẩu được mã hóa bởi hệ thống và lưu cục bộ, không xuất vào tệp sao lưu.",
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassTextField(
                    value = sync.serverURL,
                    onValueChange = { sync.serverURL = it },
                    placeholder = "Địa chỉ máy chủ, vd https://dav.jianguoyun.com/dav/",
                    icon = Icons.Outlined.Link,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                GlassTextField(
                    value = sync.username,
                    onValueChange = { sync.username = it },
                    placeholder = "Tài khoản / Email",
                    icon = Icons.Outlined.Person,
                )
                GlassTextField(
                    value = sync.password,
                    onValueChange = { sync.password = it },
                    placeholder = "Mật khẩu ứng dụng",
                    icon = Icons.Outlined.Key,
                    secure = true,
                )
                GlassTextField(
                    value = sync.remoteFolder,
                    onValueChange = { sync.remoteFolder = it },
                    placeholder = "Thư mục từ xa (mặc định iDuanJu)",
                    icon = Icons.Outlined.Folder,
                )
            }
            RowDivider()
            SwitchRow(
                title = "Tự đồng bộ đa thiết bị",
                icon = Icons.Outlined.Sync,
                sub = "Tự động gộp 2 chiều tiến độ & plugin khi mở hoặc ẩn app",
                on = sync.autoSync,
            ) { on ->
                sync.autoSync = on
                sync.saveConfig()
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassButton(
                text = sync.busy ?: "Đồng bộ 2 chiều ngay (Khuyên dùng)",
                modifier = Modifier.fillMaxWidth(),
                tone = ButtonTone.Primary,
                size = ButtonSize.Large,
                icon = Icons.Outlined.Sync,
                enabled = sync.busy == null,
                loading = sync.busy != null,
            ) { runAction { sync.syncNow() } }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassButton(
                    text = "Kiểm tra & Lưu",
                    modifier = Modifier.weight(1f),
                    tone = ButtonTone.Glass,
                    size = ButtonSize.Regular,
                    enabled = sync.busy == null,
                ) { runAction { sync.testConnection() } }
                GlassButton(
                    text = "Chỉ tải lên",
                    modifier = Modifier.weight(1f),
                    tone = ButtonTone.Glass,
                    size = ButtonSize.Regular,
                    enabled = sync.busy == null,
                ) { runAction { sync.pushOnly() } }
                GlassButton(
                    text = "Chỉ tải về",
                    modifier = Modifier.weight(1f),
                    tone = ButtonTone.Glass,
                    size = ButtonSize.Regular,
                    enabled = sync.busy == null,
                ) { runAction { sync.pullOnly() } }
            }
        }

        if (message != null) Note(message, error = isError)

        if (sync.isConfigured) {
            Group("Quản lý") {
                LinkRow("Xóa cấu hình WebDAV", Icons.Outlined.Delete, tint = c.danger) {
                    confirmClear = true
                }
            }
        }
    }

    if (confirmClear) {
        GlassConfirm(
            onDismissRequest = { confirmClear = false },
            title = "Xóa cấu hình WebDAV?",
            message = "Chỉ xóa thông tin máy chủ và mật khẩu lưu trên máy, không xóa tệp trên đám mây.",
            confirmText = "Xóa cấu hình",
            destructive = true,
            onConfirm = {
                sync.clearConfig()
                confirmClear = false
                message = "Đã xóa cấu hình WebDAV"
                isError = false
                GlassToast.show(message!!)
            },
        )
    }
}
