package app.iduanju.ui.profile

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.iduanju.IdjApp
import app.iduanju.core.cms.CMSSite
import app.iduanju.core.plugin.PluginException
import app.iduanju.core.plugin.PluginManifest
import app.iduanju.core.plugin.PluginSubscription
import app.iduanju.data.CMSStore
import app.iduanju.plugin.PluginAccountManager
import app.iduanju.plugin.PluginStore
import app.iduanju.tvbox.ImportResult
import app.iduanju.ui.components.CheckRow
import app.iduanju.ui.components.GlassConfirm
import app.iduanju.ui.components.GlassMenu
import app.iduanju.ui.components.GlassMenuDivider
import app.iduanju.ui.components.GlassMenuItem
import app.iduanju.ui.components.GlassSearchField
import app.iduanju.ui.components.GlassSpinner
import app.iduanju.ui.components.GlassSwitch
import app.iduanju.ui.components.GlassTextField
import app.iduanju.ui.components.GlassToast
import app.iduanju.ui.components.Hairline
import app.iduanju.ui.components.Motion
import app.iduanju.ui.components.PillButton
import app.iduanju.ui.components.PillTone
import app.iduanju.ui.components.PlainIconButton
import app.iduanju.ui.components.dsCard
import app.iduanju.ui.components.glassSurface
import app.iduanju.ui.components.rowClick
import app.iduanju.ui.theme.IdjColors
import app.iduanju.ui.theme.IdjThemeColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun SubscriptionDetailContent(
    sub: PluginSubscription,
    top: Dp,
    bottomInset: Dp,
    listState: LazyListState,
    adult: Boolean,
    enableCMS: Boolean,
    busy: Boolean,
    message: String?,
    error: Boolean,
    installedById: Map<String, PluginStore.Installed>,
    subPresenceCount: Map<String, Int>,
    store: PluginStore,
    cms: CMSStore,
    search: String,
    onSearchChange: (String) -> Unit,
    selectedType: String,
    onTypeChange: (String) -> Unit,
    selectedState: String,
    onStateChange: (String) -> Unit,
    runTask: (suspend () -> String) -> Unit,
    describePasted: suspend (PluginStore.Pasted) -> String,
) {
    val c = IdjThemeColors
    val subVisiblePlugins = sub.plugins.filter { it.adult != true || adult }
    val subTypes = remember(subVisiblePlugins) {
        subVisiblePlugins.map { bucketKeyFor(it.type ?: "other") }.distinct()
            .sortedBy { BUCKET_ORDER.indexOf(it).let { idx -> if (idx < 0) 99 else idx } }
    }
    val q = search.trim().lowercase()
    val filteredEntries = subVisiblePlugins.filter { e ->
        if (selectedType != "all" && bucketKeyFor(e.type ?: "other") != selectedType) return@filter false
        val inst = installedById[e.id]
        val newer = inst != null && e.version != null && PluginManifest.compare(e.version!!, inst.version) > 0
        when (selectedState) {
            "missing" -> if (inst != null) return@filter false
            "updatable" -> if (!newer) return@filter false
            "installed" -> if (inst == null) return@filter false
        }
        q.isEmpty() || "${e.name} ${e.id} ${e.description.orEmpty()} ${typeLabel(e.type.orEmpty())}".lowercase().contains(q)
    }
    val actionableFiltered = filteredEntries.filter { e ->
        val inst = installedById[e.id]
        inst == null || (e.version != null && PluginManifest.compare(e.version!!, inst.version) > 0)
    }
    val subInstalledCount = subVisiblePlugins.count { installedById.containsKey(it.id) }
    val subUpdatableCount = subVisiblePlugins.count { e ->
        val inst = installedById[e.id]
        inst != null && e.version != null && PluginManifest.compare(e.version!!, inst.version) > 0
    }
    val subVisibleCms = if (enableCMS) sub.cms.filter { it.adult != true || adult } else emptyList()

    LazyColumn(
        Modifier.fillMaxSize().imePadding(),
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = top + 10.dp, bottom = bottomInset + 56.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item("sub_header") {
            Column(Modifier.fillMaxWidth().dsCard(18.dp).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(sub.url, color = c.secondary, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace, maxLines = 2, overflow = TextOverflow.Ellipsis)
                sub.error?.takeIf { it.isNotBlank() }?.let { errText ->
                    Text("Đồng bộ thất bại: $errText", color = c.danger, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    MiniBadge("${subVisiblePlugins.size} plugin", c.accent, c.accentSoft)
                    MiniBadge("Đã cài $subInstalledCount", c.ok, c.okSoft)
                    if (subUpdatableCount > 0) MiniBadge("Có bản mới $subUpdatableCount", c.accentWarm, c.warmSoft)
                    if (subVisibleCms.isNotEmpty()) MiniBadge("${subVisibleCms.size} CMS", c.secondary, c.glass)
                }
                if (actionableFiltered.isNotEmpty()) {
                    PillButton(
                        title = "Cài / Cập nhật mục đang lọc (${actionableFiltered.size})",
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Outlined.Download,
                        small = true,
                        height = 36.dp,
                        enabled = !busy,
                    ) {
                        runTask {
                            var ok = 0; var failed = 0
                            for (e in actionableFiltered) {
                                runCatching { store.interpret(e.manifest, "订阅：" + sub.url) }
                                    .onSuccess { ok++ }.onFailure { failed++ }
                            }
                            "Đã cài/cập nhật $ok plugin" + if (failed > 0) ", lỗi $failed" else ""
                        }
                    }
                }
            }
        }

        item("sub_search_filters") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassSearchField(search, onSearchChange, placeholder = "Tìm tên, ID hoặc mô tả plugin", minHeight = 40.dp)
                if (subTypes.size > 1) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WorkbenchChip("Tất cả nhóm", selectedType == "all") { onTypeChange("all") }
                        subTypes.forEach { tk ->
                            val st = bucketStyle(c, tk)
                            WorkbenchChip(st.label, selectedType == tk, tint = st.tint) { onTypeChange(tk) }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WorkbenchChip("Tất cả ${subVisiblePlugins.size}", selectedState == "all") { onStateChange("all") }
                    WorkbenchChip("Chưa cài ${subVisiblePlugins.size - subInstalledCount}", selectedState == "missing") { onStateChange("missing") }
                    if (subUpdatableCount > 0) WorkbenchChip("Có bản mới $subUpdatableCount", selectedState == "updatable", tint = c.accentWarm) { onStateChange("updatable") }
                    WorkbenchChip("Đã cài $subInstalledCount", selectedState == "installed", tint = c.ok) { onStateChange("installed") }
                }
            }
        }

        if (message != null) item("sub_msg") { Note(message, error) }

        if (filteredEntries.isEmpty()) {
            item("sub_empty") {
                EmptyWorkbenchCard(
                    icon = Icons.Outlined.FilterAltOff,
                    title = "Không có plugin phù hợp",
                    sub = "Thử đổi danh mục hoặc xóa từ khóa tìm kiếm.",
                    actionLabel = "Đặt lại bộ lọc",
                ) { onSearchChange(""); onTypeChange("all"); onStateChange("all") }
            }
        } else {
            items(filteredEntries, key = { "sube_${it.id}_${it.manifest}" }) { e ->
                val inst = installedById[e.id]
                val newer = inst != null && e.version != null && PluginManifest.compare(e.version!!, inst.version) > 0
                val dupCount = subPresenceCount[e.id] ?: 1
                val verLine = when {
                    inst != null && newer -> "v${inst.version} → v${e.version}"
                    e.version != null -> "v${e.version}"
                    else -> null
                }
                val subLine = listOfNotNull(
                    verLine,
                    if (dupCount > 1) "Có trong $dupCount đăng ký" else null,
                    e.description?.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                Box(Modifier.fillMaxWidth().dsCard(15.dp)) {
                    EntryRow(
                        title = e.name,
                        tags = listOfNotNull(
                            e.type?.takeIf { it.isNotBlank() }?.let(::typeLabel),
                            if (e.adult == true) "18+" else null,
                            if (newer) "Có bản mới" else null,
                        ),
                        action = when { inst == null -> "Cài đặt"; newer -> "Cập nhật"; else -> null },
                        sub = subLine,
                        padded = true,
                    ) {
                        if (!busy) runTask { describePasted(store.interpret(e.manifest, "订阅：" + sub.url)) }
                    }
                }
            }
        }

        if (subVisibleCms.isNotEmpty()) {
            item("sub_cms_hdr") {
                Text("Nguồn CMS đi kèm (${subVisibleCms.size})", color = c.secondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
            }
            val uniqueSubCms = subVisibleCms.distinctBy { it.api }
            items(uniqueSubCms, key = { "subc_${it.api}" }) { e ->
                val added = cms.sites.any { st -> runCatching { app.iduanju.core.cms.MacCMS.normalize(e.api) == st.api }.getOrDefault(false) }
                Box(Modifier.fillMaxWidth().dsCard(15.dp)) {
                    EntryRow(
                        title = e.name,
                        tags = listOfNotNull("MacCMS", if (e.adult == true) "18+" else null),
                        action = if (added) null else "Thêm",
                        sub = e.api,
                        padded = true,
                    ) {
                        if (!busy) runTask { val st = cms.add(e.name, e.api, e.adult ?: false, "订阅：" + sub.url); "Đã thêm nguồn CMS ${st.name}" }
                    }
                }
            }
        }
    }
}

@Composable
internal fun HealthOverviewRow(
    enabledCount: Int,
    totalCount: Int,
    updatableCount: Int,
    subCount: Int,
    failedSubCount: Int,
    effectiveMode: PluginWorkbenchMode,
    filter: String,
    onTapEnabled: () -> Unit,
    onTapUpdatable: () -> Unit,
    onTapSubs: () -> Unit,
) {
    val c = IdjThemeColors
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        HealthStatCard(
            modifier = Modifier.weight(1f),
            label = "Đã bật",
            value = "$enabledCount",
            suffix = "/$totalCount",
            dotColor = if (enabledCount > 0) c.ok else c.tertiary,
            active = effectiveMode == PluginWorkbenchMode.WORKBENCH && filter == "enabled",
            onClick = onTapEnabled,
        )
        HealthStatCard(
            modifier = Modifier.weight(1f),
            label = "Có bản mới",
            value = "$updatableCount",
            suffix = "",
            dotColor = if (updatableCount > 0) c.accentWarm else c.ok,
            valueColor = if (updatableCount > 0) c.accentWarm else c.text,
            active = effectiveMode == PluginWorkbenchMode.WORKBENCH && filter == "updatable",
            onClick = onTapUpdatable,
        )
        HealthStatCard(
            modifier = Modifier.weight(1f),
            label = if (failedSubCount > 0) "Đăng ký lỗi" else "Đăng ký",
            value = if (failedSubCount > 0) "$failedSubCount" else "$subCount",
            suffix = if (failedSubCount > 0) "/$subCount" else "",
            dotColor = if (failedSubCount > 0) c.danger else if (subCount > 0) c.accent else c.tertiary,
            valueColor = if (failedSubCount > 0) c.danger else c.text,
            active = effectiveMode == PluginWorkbenchMode.SUBS,
            onClick = onTapSubs,
        )
    }
}

@Composable
internal fun ModeSwitcherRow(
    effectiveMode: PluginWorkbenchMode,
    showCmsTab: Boolean,
    installedCount: Int,
    subCount: Int,
    cmsCount: Int,
    batchMode: Boolean,
    onModeChange: (PluginWorkbenchMode) -> Unit,
    onBatchModeChange: (Boolean) -> Unit,
) {
    val c = IdjThemeColors
    Row(
        Modifier.fillMaxWidth().padding(bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.weight(1f)
                .clip(RoundedCornerShape(13.dp))
                .background(c.card)
                .border(0.8.dp, c.cardBorder, RoundedCornerShape(13.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            val modes = buildList {
                add(PluginWorkbenchMode.WORKBENCH to installedCount)
                add(PluginWorkbenchMode.SUBS to subCount)
                if (showCmsTab) add(PluginWorkbenchMode.CMS to cmsCount)
            }
            modes.forEach { (m, count) ->
                val on = effectiveMode == m
                Box(
                    Modifier.weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (on) c.accent else Color.Transparent)
                        .clickable { onModeChange(m) }
                        .padding(vertical = 7.dp, horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "${m.label} $count",
                        color = if (on) c.onAccent else c.secondary,
                        fontSize = 12.sp,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (effectiveMode == PluginWorkbenchMode.WORKBENCH && installedCount > 0) {
            Box(
                Modifier.clip(RoundedCornerShape(12.dp))
                    .background(if (batchMode) c.accentSoft else c.card)
                    .border(0.8.dp, if (batchMode) c.accentLine else c.cardBorder, RoundedCornerShape(12.dp))
                    .clickable { onBatchModeChange(!batchMode) }
                    .padding(horizontal = 11.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (batchMode) "Xong" else "Hàng loạt", color = if (batchMode) c.accent else c.text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
internal fun WorkbenchSearchBar(
    search: String,
    onSearchChange: (String) -> Unit,
    filter: String,
    onFilterChange: (String) -> Unit,
    totalCount: Int,
    disabledCount: Int,
    updatableCount: Int,
    loginCount: Int,
    adultCount: Int,
    showFoldToggle: Boolean,
    anyCollapsed: Boolean,
    onToggleFoldAll: () -> Unit,
) {
    val c = IdjThemeColors
    Column(Modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GlassSearchField(search, onSearchChange, placeholder = "Tìm tên, ID hoặc nguồn plugin", minHeight = 40.dp)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WorkbenchChip("Tất cả $totalCount", filter == "all") { onFilterChange("all") }
                WorkbenchChip("Đã bật", filter == "enabled", tint = c.ok) { onFilterChange("enabled") }
                if (disabledCount > 0) WorkbenchChip("Đã tắt $disabledCount", filter == "disabled") { onFilterChange("disabled") }
                if (updatableCount > 0) WorkbenchChip("Có bản mới $updatableCount", filter == "updatable", tint = c.accentWarm) { onFilterChange("updatable") }
                if (loginCount > 0) WorkbenchChip("Cần đăng nhập $loginCount", filter == "login") { onFilterChange("login") }
                if (adultCount > 0) WorkbenchChip("18+ $adultCount", filter == "adult", tint = c.danger) { onFilterChange("adult") }
            }
            if (showFoldToggle) {
                Box(
                    Modifier.clip(CircleShape).background(c.card).border(0.8.dp, c.cardBorder, CircleShape)
                        .clickable(onClick = onToggleFoldAll).padding(horizontal = 9.dp, vertical = 5.dp),
                ) {
                    Text(if (anyCollapsed) "Mở tất cả" else "Thu tất cả", color = c.secondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
internal fun BucketHeaderRow(
    style: BucketStyle,
    enabledCount: Int,
    totalCount: Int,
    updatesCount: Int,
    collapsed: Boolean,
    batchMode: Boolean,
    allSelectedInBucket: Boolean,
    allEnabled: Boolean,
    onToggleCollapse: () -> Unit,
    onToggleBucketSelect: () -> Unit,
    onToggleBucketEnabled: () -> Unit,
) {
    val c = IdjThemeColors
    val shape = if (collapsed) RoundedCornerShape(16.dp) else RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
    Row(
        Modifier.fillMaxWidth()
            .padding(top = 6.dp)
            .clip(shape)
            .background(c.card)
            .border(0.8.dp, c.cardBorder, shape)
            .clickable(onClick = onToggleCollapse)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (collapsed) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.Outlined.ExpandMore, null, tint = c.secondary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(style.tint.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(style.icon, null, tint = style.tint, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text(style.label, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(8.dp))
        Text(
            "$enabledCount/$totalCount",
            color = c.secondary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.clip(CircleShape).background(c.glass).padding(horizontal = 7.dp, vertical = 2.dp),
        )
        if (updatesCount > 0) {
            Spacer(Modifier.width(6.dp))
            MiniBadge("$updatesCount cập nhật", c.accentWarm, c.warmSoft)
        }
        Spacer(Modifier.weight(1f))
        if (batchMode) {
            Text(
                if (allSelectedInBucket) "Bỏ nhóm" else "Chọn nhóm",
                color = c.accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(CircleShape).clickable(onClick = onToggleBucketSelect).padding(horizontal = 8.dp, vertical = 4.dp),
            )
        } else {
            Text(
                if (allEnabled) "Tắt hết" else "Bật hết",
                color = if (allEnabled) c.secondary else style.tint,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(CircleShape)
                    .background(if (allEnabled) c.glass else style.tint.copy(alpha = 0.15f))
                    .clickable(onClick = onToggleBucketEnabled)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
internal fun SubscriptionSummaryCard(
    sub: PluginSubscription,
    visibleCount: Int,
    installedCount: Int,
    updatableCount: Int,
    showCmsCount: Boolean,
    onClick: () -> Unit,
) {
    val c = IdjThemeColors
    val errText = sub.error?.takeIf { it.isNotBlank() }
    val dotColor = when {
        errText != null -> c.danger
        updatableCount > 0 -> c.accentWarm
        else -> c.ok
    }
    Row(
        Modifier.fillMaxWidth().padding(bottom = 10.dp).dsCard(16.dp).rowClick(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(dotColor))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(sub.name.ifEmpty { sub.url }, color = c.text, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(errText ?: sub.url, color = if (errText != null) c.danger else c.secondary, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                MiniBadge("$visibleCount plugin", c.secondary, c.glass)
                if (installedCount > 0) MiniBadge("Đã cài $installedCount", c.ok, c.okSoft)
                if (updatableCount > 0) MiniBadge("Có bản mới $updatableCount", c.accentWarm, c.warmSoft)
                if (showCmsCount) MiniBadge("${sub.cms.size} CMS", c.secondary, c.glass)
            }
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = c.secondary, modifier = Modifier.size(20.dp))
    }
}

@Composable
internal fun FloatingBatchBar(
    visible: Boolean,
    selectedIds: MutableList<String>,
    filteredIds: List<String>,
    onBatchEnable: (Boolean) -> Unit,
    onRequestBatchDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = IdjThemeColors
    AnimatedVisibility(visible = visible, modifier = modifier, enter = Motion.riseEnter, exit = Motion.riseExit) {
        val count = selectedIds.size
        val allSelected = filteredIds.isNotEmpty() && filteredIds.all { it in selectedIds }
        Row(
            Modifier.glassSurface(RoundedCornerShape(50), shadowRadius = 18.dp, fallbackAlpha = 2.4f).padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Đã chọn $count", color = c.text, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            BatchPill(if (allSelected) "Bỏ chọn" else "Chọn hết", c.text, c.glass) {
                if (allSelected) selectedIds.removeAll(filteredIds.toSet())
                else filteredIds.forEach { if (it !in selectedIds) selectedIds.add(it) }
            }
            BatchPill("Bật", if (count > 0) c.ok else c.tertiary, if (count > 0) c.okSoft else c.glass, enabled = count > 0) { onBatchEnable(true) }
            BatchPill("Tắt", if (count > 0) c.text else c.tertiary, c.glass, enabled = count > 0) { onBatchEnable(false) }
            BatchPill("Gỡ", if (count > 0) c.danger else c.tertiary, if (count > 0) c.dangerSoft else c.glass, enabled = count > 0, onClick = onRequestBatchDelete)
        }
    }
}

@Composable
private fun HealthStatCard(
    modifier: Modifier,
    label: String,
    value: String,
    suffix: String,
    dotColor: Color,
    valueColor: Color = IdjThemeColors.text,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    val c = IdjThemeColors
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier.clip(shape)
            .background(if (active) c.accentSoft else c.card)
            .border(0.8.dp, if (active) c.accentLine else c.cardBorder, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(dotColor))
            Text(label, color = c.secondary, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, color = valueColor, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
            if (suffix.isNotEmpty()) {
                Text(suffix, color = c.secondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(bottom = 1.dp))
            }
        }
    }
}

@Composable
internal fun WorkbenchChip(label: String, selected: Boolean, tint: Color = IdjThemeColors.accent, onClick: () -> Unit) {
    val c = IdjThemeColors
    Box(
        Modifier.clip(CircleShape)
            .background(if (selected) tint.copy(alpha = 0.18f) else c.card)
            .border(0.8.dp, if (selected) tint.copy(alpha = 0.55f) else c.cardBorder, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 5.dp),
    ) {
        Text(label, color = if (selected) tint else c.secondary, fontSize = 12.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun MiniBadge(text: String, fg: Color, bg: Color) {
    Text(
        text,
        color = fg,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        modifier = Modifier.clip(CircleShape).background(bg).padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

@Composable
private fun BatchPill(label: String, fg: Color, bg: Color, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.clip(CircleShape).background(bg).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 11.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
internal fun EmptyWorkbenchCard(icon: ImageVector, title: String, sub: String, actionLabel: String, onAction: () -> Unit) {
    val c = IdjThemeColors
    Column(
        Modifier.fillMaxWidth().dsCard(18.dp).padding(horizontal = 20.dp, vertical = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(c.accentSoft), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = c.accent, modifier = Modifier.size(22.dp))
        }
        Text(title, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(sub, color = c.secondary, fontSize = 12.5.sp, lineHeight = 18.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        PillButton(actionLabel, small = true, height = 34.dp, onClick = onAction)
    }
}

@Composable
internal fun WorkbenchPluginRow(
    title: String,
    tags: List<String>,
    sub: String,
    on: Boolean,
    hasUpdate: Boolean,
    batchMode: Boolean,
    selected: Boolean,
    onToggle: (Boolean) -> Unit,
    extraActions: List<Pair<String, () -> Unit>>,
    onRemove: () -> Unit,
) {
    val c = IdjThemeColors
    var menu by remember { mutableStateOf(false) }
    val dotColor = when { hasUpdate -> c.accentWarm; on -> c.ok; else -> c.tertiary }
    Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        if (batchMode) {
            Icon(if (selected) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked, null, tint = if (selected) c.accent else c.tertiary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
        } else {
            Box(Modifier.size(8.dp).clip(CircleShape).background(dotColor))
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, color = if (on) c.text else c.secondary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                tags.forEach { t ->
                    when (t) {
                        "Có bản mới" -> MiniBadge(t, c.accentWarm, c.warmSoft)
                        "Đã đăng nhập" -> MiniBadge(t, c.ok, c.okSoft)
                        "18+" -> MiniBadge(t, c.danger, c.dangerSoft)
                        else -> Tag(t)
                    }
                }
            }
            Text(sub, color = c.secondary, fontSize = 11.5.sp, lineHeight = 16.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
        if (!batchMode) {
            Spacer(Modifier.width(6.dp))
            GlassSwitch(on, onToggle, label = title)
            Box {
                PlainIconButton(Icons.Rounded.MoreHoriz, "Thêm: $title", tint = c.secondary) { menu = true }
                GlassMenu(menu, { menu = false }) {
                    extraActions.forEach { (label, action) -> GlassMenuItem(label) { menu = false; action() } }
                    GlassMenuDivider()
                    GlassMenuItem("Gỡ cài đặt", icon = Icons.Outlined.Delete, destructive = true) { menu = false; onRemove() }
                }
            }
        } else {
            Spacer(Modifier.width(10.dp))
        }
    }
}

@Composable
internal fun SourceRow(
    icon: ImageVector,
    title: String,
    tags: List<String>,
    sub: String,
    on: Boolean,
    onToggle: (Boolean) -> Unit,
    extraActions: List<Pair<String, () -> Unit>> = emptyList(),
    onRemove: () -> Unit,
) {
    val c = IdjThemeColors
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = if (on) c.accent else c.secondary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, color = c.text, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                tags.forEach { Tag(it) }
            }
            Text(sub, color = c.secondary, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.width(8.dp))
        GlassSwitch(on, onToggle, label = title)
        Box {
            PlainIconButton(Icons.Rounded.MoreHoriz, "Thêm: $title", tint = c.secondary) { menu = true }
            GlassMenu(menu, { menu = false }) {
                extraActions.forEach { (label, action) -> GlassMenuItem(label) { menu = false; action() } }
                GlassMenuItem("Xóa", icon = Icons.Outlined.Delete, destructive = true) { menu = false; onRemove() }
            }
        }
    }
}

@Composable
internal fun EntryRow(title: String, tags: List<String>, action: String?, sub: String? = null, padded: Boolean = false, onAction: () -> Unit) {
    val c = IdjThemeColors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .padding(start = if (padded) 14.dp else 0.dp, end = if (padded) 8.dp else 0.dp, top = if (padded) 8.dp else 0.dp, bottom = if (padded) 8.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                tags.forEach { t ->
                    when (t) {
                        "Có bản mới" -> MiniBadge(t, c.accentWarm, c.warmSoft)
                        "18+" -> MiniBadge(t, c.danger, c.dangerSoft)
                        else -> Tag(t)
                    }
                }
            }
            sub?.takeIf { it.isNotBlank() }?.let {
                Text(it, color = c.secondary, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
            }
        }
        if (action != null) TextAction(action, onClick = onAction) else Text("Đã cài", color = c.ok, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 12.dp))
    }
}

@Composable
internal fun PluginDomainsDialog(
    pluginId: String,
    pluginName: String,
    store: PluginStore,
    onDismiss: () -> Unit,
    onToast: (String?, String?) -> Unit,
) {
    val c = IdjThemeColors
    val manifest = remember(pluginId) { store.manifest(pluginId) }
    val builtinDomains = remember(manifest) {
        ((manifest?.httpDomains ?: emptyList()) + (manifest?.mediaDomains ?: emptyList())).distinct()
    }
    val pluginEntry = store.plugins.firstOrNull { it.id == pluginId }
    val extraDomains = pluginEntry?.extraDomains.orEmpty()
    var input by remember { mutableStateOf("") }

    fun submitNewDomain() {
        val raw = input.trim().removePrefix("https://").removePrefix("http://").substringBefore('/')
        if (raw.isEmpty()) return
        if (store.addDomain(pluginId, raw)) {
            input = ""
            onToast("Đã thêm quyền tên miền: $raw", null)
        } else {
            onToast(null, "Tên miền không hợp lệ (hỗ trợ example.com hoặc *.example.com, không dùng IP)")
        }
    }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            Modifier
                .padding(horizontal = 20.dp)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .heightIn(min = 260.dp, max = 580.dp)
                .glassSurface(RoundedCornerShape(24.dp), shadowRadius = 24.dp, fallbackAlpha = 2.4f)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.fillMaxWidth()) {
                Text("$pluginName · Quyền tên miền", color = c.text, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Khi nguồn đổi tên miền hoặc dùng máy chủ ảnh mới, có thể thêm thủ công hoặc qua hộp thoại cấp quyền.", color = c.secondary, fontSize = 12.sp, lineHeight = 17.sp)
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) {
                    GlassTextField(
                        input,
                        { input = it },
                        placeholder = "example.com hoặc *.example.com",
                        keyboardOptions = UrlKeyboard,
                        keyboardActions = KeyboardActions(onDone = { submitNewDomain() }),
                    )
                }
                PillButton(
                    title = "Thêm",
                    small = true,
                    enabled = input.trim().isNotEmpty(),
                ) {
                    submitNewDomain()
                }
            }

            LazyColumn(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(c.bg.copy(alpha = 0.55f))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (extraDomains.isNotEmpty()) {
                    item("hdr_extra") {
                        Text("Đã cấp quyền thêm (${extraDomains.size})", color = c.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    items(extraDomains, key = { "extra_$it" }) { dom ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(dom, color = c.text, fontSize = 13.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
                            app.iduanju.ui.components.GlassTextButton("Gỡ", color = c.danger, fontSize = 12.5.sp) {
                                store.removeDomain(pluginId, dom)
                                onToast("Đã gỡ quyền tên miền: $dom", null)
                            }
                        }
                    }
                }
                item("hdr_builtin") {
                    Text(
                        "Tên miền trong manifest (${builtinDomains.size})",
                        color = c.secondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = if (extraDomains.isNotEmpty()) 6.dp else 0.dp),
                    )
                }
                if (builtinDomains.isEmpty()) {
                    item("empty_builtin") {
                        Text("Manifest không khai báo tên miền cố định", color = c.tertiary, fontSize = 12.sp)
                    }
                } else {
                    items(builtinDomains, key = { "builtin_$it" }) { dom ->
                        Text(dom, color = c.secondary, fontSize = 12.5.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextAction("Đóng", onClick = onDismiss)
            }
        }
    }
}

@Composable
internal fun PluginLogDialog(
    pluginId: String,
    pluginName: String,
    store: PluginStore,
    onDismiss: () -> Unit,
    onToast: (String) -> Unit,
) {
    val c = IdjThemeColors
    val clip = LocalClipboardManager.current
    var lines by remember(pluginId) { mutableStateOf(store.logLines(pluginId)) }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            Modifier
                .padding(horizontal = 20.dp)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .heightIn(min = 240.dp, max = 560.dp)
                .glassSurface(RoundedCornerShape(24.dp), shadowRadius = 24.dp, fallbackAlpha = 2.4f)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Nhật ký $pluginName", color = c.text, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${lines.size} dòng nhật ký", color = c.secondary, fontSize = 12.sp)
                }
                TextAction("Làm mới") { lines = store.logLines(pluginId) }
                if (lines.isNotEmpty()) {
                    TextAction("Sao chép") {
                        clip.setText(androidx.compose.ui.text.AnnotatedString(lines.joinToString("\n")))
                        onToast("Đã sao chép nhật ký")
                    }
                    app.iduanju.ui.components.GlassTextButton("Xóa hết", color = c.danger, fontSize = 13.sp) {
                        store.clearLogs(pluginId)
                        lines = emptyList()
                        onToast("Đã xóa nhật ký «$pluginName»")
                    }
                }
            }
            if (lines.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("Chưa có nhật ký chạy", color = c.tertiary, fontSize = 13.sp)
                }
            } else {
                LazyColumn(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.bg.copy(alpha = 0.55f))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(lines.asReversed()) { line ->
                        Text(
                            line,
                            color = c.text,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextAction("Đóng", onClick = onDismiss)
            }
        }
    }
}

private val UrlKeyboard = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done, autoCorrectEnabled = false)

@Composable
internal fun InputDialog(title: String, hint: String, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    val trimmed = text.trim()
    val ready = trimmed.isNotEmpty()
    GlassConfirm(onDismiss, title, "Thêm", { onDone(trimmed) }, message = hint, confirmEnabled = ready) {
        GlassTextField(text, { text = it }, placeholder = "https://…", keyboardOptions = UrlKeyboard, keyboardActions = KeyboardActions(onDone = { if (ready) onDone(trimmed) }))
    }
}

@Composable
internal fun PasteDialog(onDismiss: () -> Unit, onDone: (String) -> Unit) {
    val clip = LocalClipboardManager.current
    var text by remember { mutableStateOf("") }
    GlassConfirm(onDismiss, "Dán nội dung Plugin", "Cài đặt", { onDone(text) }, confirmEnabled = text.isNotBlank()) {
        GlassTextField(text, { text = it }, placeholder = ".idjplugin, danh sách M3U hoặc cấu hình TVBox JSON", singleLine = false, minLines = 5, maxLines = 8, fontSize = 13.sp)
        TextAction("Dán từ bộ nhớ tạm") { clip.getText()?.text?.let { text = it } }
    }
}

@Composable
internal fun CMSDialog(adultUnlocked: Boolean, onDismiss: () -> Unit, onDone: (String, String, Boolean) -> Unit) {
    var name by remember { mutableStateOf("") }
    var api by remember { mutableStateOf("") }
    var adult by remember { mutableStateOf(false) }
    val ready = api.trim().isNotEmpty()
    GlassConfirm(onDismiss, "Thêm nguồn CMS", "Thêm", { onDone(name.trim(), api.trim(), adultUnlocked && adult) }, message = "Hỗ trợ http(s)://; địa chỉ HTTP hoặc IP nội bộ hãy thêm ở «Cấu hình TVBox → Thêm nguồn thủ công».", confirmEnabled = ready) {
        GlassTextField(name, { name = it }, label = "Tên (có thể bỏ trống)")
        Spacer(Modifier.height(10.dp))
        GlassTextField(api, { api = it }, label = "Địa chỉ API", placeholder = "https://…/api.php/provide/vod/", keyboardOptions = UrlKeyboard, keyboardActions = KeyboardActions(onDone = { if (ready) onDone(name.trim(), api.trim(), adultUnlocked && adult) }))
        if (adultUnlocked) CheckRow("Nguồn 18+ (chỉ hiện sau khi mở khóa nội dung 18+)", adult, { adult = it })
    }
}

internal fun typeLabel(t: String) = when (t) { "video" -> "Phim dài"; "shortdrama" -> "Phim ngắn"; "comic" -> "Truyện tranh"; "live" -> "Trực tiếp"; "music" -> "Nhạc"; "novel" -> "Tiểu thuyết"; else -> t }
internal fun originLabel(o: String) = when {
    o == "内置" -> "iDuanJu"; o == "paste" -> "Dán"; o == "file" -> "Tệp"; o.startsWith("订阅：") -> "Đăng ký"
    o.startsWith("https://") -> runCatching { java.net.URI(o).host }.getOrNull() ?: "URL"; else -> o
}
