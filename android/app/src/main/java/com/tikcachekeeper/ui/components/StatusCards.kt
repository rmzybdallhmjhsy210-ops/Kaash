package com.tikcachekeeper.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tikcachekeeper.scanner.ScanReport
import com.tikcachekeeper.shizuku.ShizukuStatus

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UnifiedAccessAndScanCard(
    shizukuStatus: ShizukuStatus,
    hasMediaPermission: Boolean,
    hasSafFolder: Boolean,
    isScanning: Boolean,
    lastReport: ScanReport?,
    onScanNow: () -> Unit,
    onRequestMediaPermission: () -> Unit,
    onPickCacheFolder: () -> Unit,
    onRequestShizukuPermission: () -> Unit,
    onOpenShizuku: () -> Unit,
    onOpenGuide: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasPrivilegedAccess = shizukuStatus == ShizukuStatus.READY || hasSafFolder
    val isReady = hasPrivilegedAccess || hasMediaPermission

    val statusTitle = when {
        shizukuStatus == ShizukuStatus.READY -> "متصل عبر Shizuku وجاهز للفحص"
        hasSafFolder -> "مجلد الكاش مربوط بنجاح"
        shizukuStatus == ShizukuStatus.PERMISSION_REQUIRED -> "اضغط منح صلاحية Shizuku لإكمال الربط"
        hasMediaPermission -> "جاهز للمسح السريع (أو اربط مجلد الكاش)"
        else -> "تجهيز الوصول لفيديوهات تيك توك"
    }

    val statusHint = when {
        shizukuStatus == ShizukuStatus.READY ->
            "يفحص تلقائياً مجلد cachev2 ومسارات كاش تيك توك (بما فيها ملفات .mdl) والوسائط المحلية."
        hasSafFolder ->
            "تم اختيار مجلد الكاش يدوياً دون الحاجة للتصحيح اللاسلكي."
        shizukuStatus == ShizukuStatus.PERMISSION_REQUIRED ->
            "تطبيق Shizuku يعمل الآن! امنحه الموافقة ليتمكن التطبيق من قراءة Android/data."
        else ->
            "على أندرويد 11+ يمنع النظام قراءة مجلدات تيك توك تلقائياً دون Shizuku أو اختيار المجلد، بينما يمكنك المسح الفوري للملفات المتاحة."
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isReady) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = if (hasPrivilegedAccess) {
                            MaterialTheme.colorScheme.primary
                        } else if (isReady) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = statusTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                TextButton(onClick = onOpenGuide) {
                    Icon(Icons.Rounded.Info, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("دليل مبسط")
                }
            }

            Spacer(Modifier.height(4.dp))
            Text(
                text = statusHint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(10.dp))

            Button(
                onClick = onScanNow,
                enabled = !isScanning,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isScanning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("جاري فحص الكاش وإصلاح المقاطع...")
                } else {
                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("فحص كاش تيك توك الآن")
                }
            }

            Spacer(Modifier.height(8.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!hasMediaPermission) {
                    OutlinedButton(onClick = onRequestMediaPermission) {
                        Icon(Icons.Rounded.PermMedia, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("إذن الفيديو")
                    }
                }

                OutlinedButton(onClick = onPickCacheFolder) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (hasSafFolder) "تغيير مجلد الكاش" else "اختيار مجلد الكاش")
                }

                when (shizukuStatus) {
                    ShizukuStatus.PERMISSION_REQUIRED -> {
                        Button(onClick = onRequestShizukuPermission) {
                            Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("منح صلاحية Shizuku")
                        }
                    }
                    ShizukuStatus.NOT_RUNNING -> {
                        OutlinedButton(onClick = onOpenShizuku) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("تشغيل Shizuku")
                        }
                    }
                    ShizukuStatus.NOT_INSTALLED, ShizukuStatus.READY -> Unit
                }
            }

            lastReport?.let { report ->
                if (report.diagnosticSummary.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = report.diagnosticSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AccessibilityTrackerCard(
    enabled: Boolean,
    watchThresholdSeconds: Int,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.AccessibilityNew,
                        contentDescription = null,
                        tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (enabled) "متتبع المشاهدة مفعّل" else "فرز تلقائي للمشاهدة (اختياري)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (enabled) {
                        "يرصد التصفح النشط في تيك توك (${watchThresholdSeconds} ث) لنقل الفيديوهات تلقائياً."
                    } else {
                        "فعّل خدمة «TikCacheKeeper» لفرز الفيديوهات تلقائياً بين لم تشاهدها وشاهدتها اليوم."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!enabled) {
                Spacer(Modifier.width(8.dp))
                OutlinedButton(onClick = onOpenSettings) {
                    Text("تفعيل")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupGuideSheet(
    onPickCacheFolder: () -> Unit,
    onOpenShizuku: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Text(
                text = "كيف تظهر فيديوهات تيك توك بسرعة؟",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "تفرض أنظمة أندرويد 11 إلى 15 حماية على مجلد Android/data الخاص بتطبيق تيك توك بحيث لا يستطيع أي تطبيق عادي قراءته دون إذن من النظام.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(14.dp))
            HorizontalDivider()
            Spacer(Modifier.height(14.dp))

            Text(
                text = "الطريقة 1 (الأبسط — اختيار المجلد مباشرة)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "1. اضغط «اختيار مجلد الكاش» بالأسفل.\n2. انتقل إلى Android ثم data ثم com.zhiliaoapp.musically ثم cache واضغط «استخدام هذا المجلد».\n(ملاحظة: بعض هواتف أندرويد 14/15 تمنع هذا الخيار، عندها استخدم الطريقة 2).",
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = {
                onDismiss()
                onPickCacheFolder()
            }) {
                Text("اختيار مجلد الكاش الآن")
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(Modifier.height(14.dp))

            Text(
                text = "الطريقة 2 (عبر Shizuku — تعمل على أندرويد 13 و14 و15)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "1. افتح تطبيق تيك توك وشاهد 2-3 فيديوهات حتى تُخزّن في الكاش.\n2. في خيارات المطور فعّل «تصحيح الأخطاء اللاسلكي».\n   • لهواتف Xiaomi / Redmi / POCO: فعّل أيضاً خيار «تصحيح أخطاء USB (إعدادات الأمان)» وإلا سيرفض النظام قراءة الكاش.\n3. افتح تطبيق Shizuku واضغط Start حتى يظهر (Running).\n4. عد إلى TikCacheKeeper واضغط «منح صلاحية Shizuku» ثم «فحص كاش تيك توك الآن».",
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    onDismiss()
                    onOpenShizuku()
                }) {
                    Text("فتح Shizuku")
                }
                OutlinedButton(onClick = onDismiss) {
                    Text("حسناً، فهمت")
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
