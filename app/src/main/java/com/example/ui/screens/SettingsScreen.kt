package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.AppSettings
import com.example.data.CameraPreviewSize
import com.example.data.VideoQualityOption
import com.example.domain.TimeFormatter
import com.example.ui.StorageStats
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.OnNeonDark
import com.example.ui.theme.SignalRed
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    settings: AppSettings,
    storageStats: StorageStats,
    onRefreshStorage: () -> Unit,
    onSetAutoStartCamera: (Boolean) -> Unit,
    onSetAutoSavePbVideo: (Boolean) -> Unit,
    onSetRecordAudio: (Boolean) -> Unit,
    onSetVideoQuality: (VideoQualityOption) -> Unit,
    onSetCameraPreviewSize: (CameraPreviewSize) -> Unit,
    onSetInspectionEnabled: (Boolean) -> Unit,
    onSetInspectionSoundEnabled: (Boolean) -> Unit,
    onSetHoldDelay: (Int) -> Unit,
    onSetHaptic: (Boolean) -> Unit,
    onSetTimerSound: (Boolean) -> Unit,
    onSetPbSound: (Boolean) -> Unit,
    onSetDarkMode: (Boolean) -> Unit,
    onSetKeepScreenOn: (Boolean) -> Unit,
    onSetShowScrambleOnTimer: (Boolean) -> Unit,
    onSetDualCameraEnabled: (Boolean) -> Unit,
    onCleanTempCache: () -> Unit,
    onDeleteAllData: () -> Unit,
    onBuildBackupJson: suspend () -> String,
    onBuildBackupCsv: suspend () -> String,
    onRestoreBackupJson: suspend (String) -> Int,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showDeleteAllConfirm by remember { mutableStateOf(false) }
    var pendingRestoreJson by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { onRefreshStorage() }

    val cameraPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onSetAutoStartCamera(true)
        else {
            onSetAutoStartCamera(false)
            onMessage("Chưa cấp quyền camera.")
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        onSetRecordAudio(granted)
        if (!granted) onMessage("Chưa cấp quyền micro — video vẫn ghi hình bình thường.")
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val json = onBuildBackupJson()
                    context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                    onMessage("Đã xuất bản sao lưu JSON thành công.")
                } catch (_: Exception) {
                    onMessage("Không thể lưu tệp JSON.")
                }
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val csv = onBuildBackupCsv()
                    context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
                    onMessage("Đã xuất lịch sử CSV thành công.")
                } catch (_: Exception) {
                    onMessage("Không thể lưu tệp CSV.")
                }
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    if (!text.isNullOrBlank()) {
                        pendingRestoreJson = text
                    } else {
                        onMessage("Tệp sao lưu trống.")
                    }
                } catch (_: Exception) {
                    onMessage("Không thể đọc tệp sao lưu.")
                }
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 14.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Cài đặt", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        }

        // Camera & Recording
        item {
            SettingsSectionCard(title = "Camera trước & Video kỷ lục", icon = Icons.Rounded.Videocam) {
                SettingsToggleRow(
                    title = "Tự động bật camera trước",
                    subtitle = "Tự mở camera khi khởi động ứng dụng (mặc định BẬT)",
                    checked = settings.autoStartCamera,
                    onCheckedChange = { enabled ->
                        if (enabled) {
                            val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                            if (ok) onSetAutoStartCamera(true) else cameraPermLauncher.launch(Manifest.permission.CAMERA)
                        } else {
                            onSetAutoStartCamera(false)
                        }
                    },
                    testTag = "settings_camera_switch",
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                SettingsToggleRow(
                    title = "Camera kép (Video kép)",
                    subtitle = "1 khung quay toàn bộ + 1 khung 1/6 bên trái quay tay/cube (nếu máy hỗ trợ)",
                    checked = settings.dualCameraEnabled,
                    onCheckedChange = onSetDualCameraEnabled,
                    testTag = "settings_dual_camera_switch",
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                SettingsToggleRow(
                    title = "Lưu video PB & gần PB (+≤3s)",
                    subtitle = "Ví dụ kỷ lục 30s thì lượt ≤33s vẫn tự động lưu video",
                    checked = settings.autoSavePbVideo,
                    onCheckedChange = onSetAutoSavePbVideo,
                    testTag = "settings_autosave_pb_switch",
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                SettingsToggleRow(
                    title = "Ghi âm micro",
                    subtitle = "Ghi kèm âm thanh nếu đã cấp quyền micro",
                    checked = settings.recordAudioEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled) {
                            val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                            if (ok) onSetRecordAudio(true) else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        } else {
                            onSetRecordAudio(false)
                        }
                    },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Column(modifier = Modifier.padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Chất lượng video", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VideoQualityOption.entries.forEach { q ->
                            val isSel = settings.videoQuality == q
                            Surface(
                                onClick = { onSetVideoQuality(q) },
                                color = if (isSel) NeonCyan.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (isSel) NeonCyan else MaterialTheme.colorScheme.outline),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("quality_option_${q.code}"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(q.label, color = if (isSel) NeonCyan else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
                Column(modifier = Modifier.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Kích thước khung camera", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CameraPreviewSize.entries.forEach { sz ->
                            val isSel = settings.cameraPreviewSize == sz
                            Surface(
                                onClick = { onSetCameraPreviewSize(sz) },
                                color = if (isSel) NeonCyan.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (isSel) NeonCyan else MaterialTheme.colorScheme.outline),
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(sz.label, color = if (isSel) NeonCyan else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Timer & Inspection
        item {
            SettingsSectionCard(title = "Đồng hồ & Kiểm tra 15 giây", icon = Icons.Rounded.Timer) {
                SettingsToggleRow(
                    title = "Chế độ kiểm tra 15 giây (WCA)",
                    subtitle = "Đếm ngược trước khi giải (+2 sau 15s, DNF sau 17s)",
                    checked = settings.inspectionEnabled,
                    onCheckedChange = onSetInspectionEnabled,
                    testTag = "settings_inspection_switch",
                )
                if (settings.inspectionEnabled) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    SettingsToggleRow(
                        title = "Âm cảnh báo kiểm tra (8s & 12s)",
                        subtitle = "Phát tiếng bíp cảnh báo những giây cuối",
                        checked = settings.inspectionSoundEnabled,
                        onCheckedChange = onSetInspectionSoundEnabled,
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Column(modifier = Modifier.padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Thời gian giữ trước khi bắt đầu", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(300, 500, 1000).forEach { ms ->
                            val isSel = settings.holdDelayMillis == ms
                            Surface(
                                onClick = { onSetHoldDelay(ms) },
                                color = if (isSel) NeonGreen.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (isSel) NeonGreen else MaterialTheme.colorScheme.outline),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("hold_delay_$ms"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("${ms}ms", color = if (isSel) NeonGreen else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily))
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                SettingsToggleRow("Âm thanh bắt đầu / dừng", "Phát âm báo ngắn khi thả tay và dừng đồng hồ", settings.timerSoundEnabled, onSetTimerSound)
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                SettingsToggleRow("Rung phản hồi", "Rung khi sẵn sàng, bắt đầu và dừng", settings.hapticEnabled, onSetHaptic)
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                SettingsToggleRow("Âm báo phá kỷ lục mới", "Chuông chúc mừng khi lập kỷ lục cá nhân", settings.pbSoundEnabled, onSetPbSound)
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                SettingsToggleRow("Giữ sáng màn hình", "Không tắt màn hình khi ở màn hình Bấm giờ", settings.keepScreenOn, onSetKeepScreenOn)
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                SettingsToggleRow(
                    title = "Hiện công thức Scramble (U2, B2…)",
                    subtitle = "Mặc định TẮT để tiết kiệm khoảng trống cho đồng hồ và camera",
                    checked = settings.showScrambleOnTimer,
                    onCheckedChange = onSetShowScrambleOnTimer,
                    testTag = "settings_show_scramble_switch",
                )
            }
        }

        // Theme
        item {
            SettingsSectionCard(title = "Giao diện", icon = Icons.Rounded.DarkMode) {
                SettingsToggleRow("Dark Mode (Esports)", "Giao diện nền tối tương phản cao", settings.darkMode, onSetDarkMode, "settings_dark_mode_switch")
            }
        }

        // Backup & Restore + Storage
        item {
            SettingsSectionCard(title = "Sao lưu, Khôi phục & Bộ nhớ", icon = Icons.Rounded.Storage) {
                StorageInfoRow("Dung lượng trống trên máy", TimeFormatter.formatFileSize(storageStats.availableBytes))
                StorageInfoRow("Video kỷ lục đã lưu", TimeFormatter.formatFileSize(storageStats.pbVideosBytes))
                StorageInfoRow("Bộ nhớ tạm video", TimeFormatter.formatFileSize(storageStats.tempCacheBytes))
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { exportCsvLauncher.launch("rubik_3x3_history.csv") },
                        modifier = Modifier.weight(1f).height(48.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp), tint = NeonCyan)
                        Spacer(Modifier.width(5.dp))
                        Text("Xuất CSV", color = NeonCyan)
                    }
                    OutlinedButton(
                        onClick = { exportJsonLauncher.launch("rubik_3x3_backup.json") },
                        modifier = Modifier.weight(1f).height(48.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp), tint = NeonGreen)
                        Spacer(Modifier.width(5.dp))
                        Text("Xuất JSON", color = NeonGreen)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { importJsonLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.weight(1f).height(48.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(16.dp), tint = NeonCyan)
                        Spacer(Modifier.width(5.dp))
                        Text("Khôi phục", color = NeonCyan)
                    }
                    OutlinedButton(
                        onClick = onCleanTempCache,
                        modifier = Modifier.weight(1f).height(48.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(5.dp))
                        Text("Dọn tạm", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { showDeleteAllConfirm = true },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    border = BorderStroke(1.dp, SignalRed.copy(alpha = 0.55f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SignalRed),
                ) {
                    Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Xóa toàn bộ dữ liệu 3x3")
                }
            }
        }

        // Privacy
        item {
            SettingsSectionCard(title = "Quyền riêng tư & Ngoại tuyến", icon = Icons.Rounded.Lock) {
                Text(
                    text = "Hoạt động 100% ngoại tuyến. Không đăng nhập, không máy chủ, không quảng cáo, không thu thập dữ liệu. Camera chỉ chạy khi ứng dụng đang mở và không tự quay nền.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (showDeleteAllConfirm) {
        ConfirmDeleteDialog(
            title = "Xóa toàn bộ dữ liệu 3x3?",
            message = "Tất cả thành tích và video kỷ lục 3x3 sẽ bị xóa vĩnh viễn khỏi điện thoại.",
            confirmText = "Xóa hết",
            onConfirm = {
                onDeleteAllData()
                showDeleteAllConfirm = false
            },
            onDismiss = { showDeleteAllConfirm = false },
        )
    }

    pendingRestoreJson?.let { json ->
        ConfirmDeleteDialog(
            title = "Ghi đè dữ liệu hiện tại?",
            message = "Khôi phục từ bản sao lưu JSON sẽ thay thế toàn bộ lịch sử hiện có trên máy.",
            confirmText = "Khôi phục",
            onConfirm = {
                pendingRestoreJson = null
                scope.launch { onRestoreBackupJson(json) }
            },
            onDismiss = { pendingRestoreJson = null },
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 4.dp)) {
                Icon(icon, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
            }
            content()
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = OnNeonDark, checkedTrackColor = NeonCyan),
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier,
        )
    }
}

@Composable
private fun StorageInfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily), color = MaterialTheme.colorScheme.onSurface)
    }
}
