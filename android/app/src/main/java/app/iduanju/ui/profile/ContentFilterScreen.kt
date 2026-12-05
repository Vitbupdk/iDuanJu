package app.iduanju.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.iduanju.IdjApp
import app.iduanju.core.util.ContentFilter
import app.iduanju.ui.theme.IdjThemeColors

/**
 * 我的 → 内容过滤词表：把宿主过滤词表交给用户自己维护。
 *
 * 默认值是随包分发的种子（含未成年人与非自愿两组），保存后立刻推入 [ContentFilter] 与黄果的
 * `HuangguoClient.nonConsent`，对所有插件 / 采集站 / TVBox / 黄果结果生效；清空即关闭对应一组。
 */
@Composable
fun ContentFilterScreen(onBack: () -> Unit) {
    val c = IdjThemeColors
    val store = IdjApp.instance.contentFilter

    var cjk by remember { mutableStateOf(ContentFilter.encode(store.cjk)) }
    var latin by remember { mutableStateOf(ContentFilter.encode(store.latin)) }
    var nonConsent by remember { mutableStateOf(ContentFilter.encode(store.nonConsent)) }
    var flash by remember { mutableStateOf<String?>(null) }

    // 恢复默认 / 外部改动后同步回输入框。
    LaunchedEffect(store.cjk, store.latin, store.nonConsent) {
        cjk = ContentFilter.encode(store.cjk)
        latin = ContentFilter.encode(store.latin)
        nonConsent = ContentFilter.encode(store.nonConsent)
    }

    val pendingCjk = remember(cjk) { ContentFilter.parse(cjk) }
    val pendingLatin = remember(latin) { ContentFilter.parse(latin) }
    val pendingNonConsent = remember(nonConsent) { ContentFilter.parse(nonConsent) }
    val dirty = pendingCjk != store.cjk || pendingLatin != store.latin || pendingNonConsent != store.nonConsent

    SettingsPage("Bộ lọc từ khóa", onBack) {
        Group {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Danh sách từ do bạn quản lý", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = c.text)
                Text(
                    "Kết quả từ Plugin, CMS, TVBox, Hoàng Quả và Truyện tranh sẽ bị ẩn nếu tiêu đề hoặc thẻ khớp bất kỳ từ nào dưới đây.",
                    fontSize = 12.sp, lineHeight = 18.sp, color = c.secondary,
                )
                Text(
                    "Danh sách chỉ lưu cục bộ trên máy, nhấn «Lưu» để áp dụng ngay không cần khởi động lại; không đi kèm bản sao lưu.",
                    fontSize = 12.sp, lineHeight = 18.sp, color = c.secondary,
                )
                Text(
                    "Để trống một nhóm tương đương tắt lọc nhóm đó.",
                    fontSize = 12.sp, lineHeight = 18.sp, color = c.secondary,
                )
            }
        }

        Group("Liên quan trẻ vị thành niên · CJK", footer = "Khớp chữ Hán giản/phồn thể, tiếng Nhật trong tiêu đề/thẻ. Mỗi dòng một từ.") {
            WordField(pendingCjk.size, cjk) { cjk = it }
        }

        Group("Liên quan trẻ vị thành niên · Latin", footer = "Khớp nguyên từ, tự xử lý khoảng trắng & dấu nối. Mỗi dòng một từ.") {
            WordField(pendingLatin.size, latin) { latin = it }
        }

        Group("Chủ đề không đồng thuận", footer = "Chỉ áp dụng cho tiêu đề và phụ đề phim Hoàng Quả. Mỗi dòng một từ.") {
            WordField(pendingNonConsent.size, nonConsent) { nonConsent = it }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = {
                    store.save(pendingCjk, pendingLatin, pendingNonConsent)
                    flash = if (store.minorsFilterOff) "Đã lưu · Nhóm vị thành niên trống, hiện đang tắt lọc" else "Đã lưu · Áp dụng ngay"
                },
                enabled = dirty,
                modifier = Modifier.weight(1f),
            ) { Text(if (dirty) "Lưu & Áp dụng" else "Đã cập nhật", fontWeight = FontWeight.Bold) }
            OutlinedButton(onClick = {
                store.resetToDefaults()
                flash = "Đã khôi phục mặc định"
            }, enabled = !(store.isDefault && !dirty)) { Text("Khôi phục mặc định") }
        }

        flash?.let {
            Text(it, fontSize = 12.sp, color = c.accent, modifier = Modifier.fillMaxWidth().padding(top = 2.dp))
        }
    }
}

@Composable
private fun WordField(count: Int, value: String, onChange: (String) -> Unit) {
    val c = IdjThemeColors
    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            if (count == 0) "0 từ · Nhóm này đang tắt lọc" else "$count từ",
            fontSize = 12.sp, color = if (count == 0) c.accent else c.secondary,
        )
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            placeholder = { Text("Mỗi dòng một từ", fontSize = 13.sp) },
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 132.dp, max = 260.dp),
        )
    }
}
