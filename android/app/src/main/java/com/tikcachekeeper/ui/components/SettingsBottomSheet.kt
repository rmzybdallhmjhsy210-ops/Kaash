package com.tikcachekeeper.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tikcachekeeper.data.prefs.UserSettings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsBottomSheet(
    settings: UserSettings,
    skippedCount: Int,
    onSelectRetentionDays: (Int) -> Unit,
    onSelectWatchThreshold: (Int) -> Unit,
    onRunCleanupNow: () -> Unit,
    onDismiss: () -> Unit
) {
    val retentionOptions = listOf(
        1 to "يوم واحد",
        2 to "يومان",
        3 to "3 أيام",
        7 to "7 أيام",
        -1 to "إيقاف الحذف"
    )
    val thresholdOptions = listOf(1, 2, 3, 5)

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Text(
                text = "إعدادات التنظيف والتتبع",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            Spacer(Modifier.height(16.dp))
            Text(
                text = "مدة الاحتفاظ التلقائي قبل الحذف",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "لا يشمل الحذف التلقائي الفيديوهات المحفوظة دائماً في الاستوديو.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                retentionOptions.forEach { (days, label) ->
                    FilterChip(
                        selected = settings.retentionDays == days,
                        onClick = { onSelectRetentionDays(days) },
                        label = { Text(label) }
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))

            Text(
                text = "مدة المشاهدة النشطة في تيك توك",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "المدة اللازمة لوسم الفيديو كـ «شاهدتها اليوم» عبر خدمة إمكانية الوصول.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                thresholdOptions.forEach { sec ->
                    FilterChip(
                        selected = settings.watchThresholdSeconds == sec,
                        onClick = { onSelectWatchThreshold(sec) },
                        label = { Text("$sec ثانية") }
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(Modifier.height(14.dp))

            val summary = settings.lastCleanup
            val freedMb = String.format(Locale.US, "%.1f", summary.freedBytes / (1024.0 * 1024.0))
            val lastRunText = if (summary.lastRunEpochMs > 0L) {
                SimpleDateFormat("yyyy/MM/dd hh:mm a", Locale.forLanguageTag("ar")).format(Date(summary.lastRunEpochMs))
            } else {
                "لم يتم التشغيل بعد"
            }

            Text(
                text = "ملخص آخر تنظيف تلقائي",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "الملفات المحذوفة: ${summary.deletedCount} · المساحة الموفّرة: $freedMb MB",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = "آخر تشغيل: $lastRunText · ملفات كاش مستبعدة بأمان: $skippedCount",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onRunCleanupNow,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("تشغيل التنظيف الآن")
                }
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("إغلاق")
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
