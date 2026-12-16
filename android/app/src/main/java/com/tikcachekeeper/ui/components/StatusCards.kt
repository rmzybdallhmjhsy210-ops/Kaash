package com.tikcachekeeper.ui.components

import android.os.Build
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
    val showSafOnMainCard = Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
        shizukuStatus != ShizukuStatus.READY &&
        shizukuStatus != ShizukuStatus.PERMISSION_REQUIRED

    val statusTitle = when {
        shizukuStatus == ShizukuStatus.READY -> "Shizuku متصل ومصرّح له"
        shizukuStatus == ShizukuStatus.PERMISSION_REQUIRED -> "Shizuku يعمل! اضغط لمنح الإذن"
        hasSafFolder -> "مجلد الكاش مربوط بنجاح"
        hasMediaPermission -> "جاهز للمسح السريع"
        else -> "تجهيز الوصول لكاش تيك توك"
    }

    val statusHint = when {
        shizukuStatus == ShizukuStatus.READY ->
            "لا حاجة لمدير الملفات! يقرأ مباشرة مجلدات cache و cachev2 وإصلاح مقاطع .mdl تلقائياً."
        shizukuStatus == ShizukuStatus.PERMISSION_REQUIRED ->
            "لا تفتح مدير الملفات! فقط اضغط الزر بالأسفل ثم وافق في نافذة Shizuku ليتم سحب الفيديوهات فوراً."
        hasSafFolder ->
            "تم اختيار مجلد الكاش بنجاح."
        else ->
            "على أندرويد 14/15 شغّل Shizuku عبر التصحيح اللاسلكي ثم اضغط فحص، بدون الحاجة لمدير الملفات."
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

            if (shizukuStatus == ShizukuStatus.PERMISSION_REQUIRED) {
                Button(
                    onClick = onRequestShizukuPermission,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("منح صلاحية Shizuku والبدء فوراً")
                }
            } else {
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
                        Text(
                            if (shizukuStatus == ShizukuStatus.READY) {
                                "فحص كاش تيك توك عبر Shizuku"
                            } else {
                                "فحص كاش تيك توك الآن"
                            }
                        )
                    }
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

                if (showSafOnMainCard) {
                    OutlinedButton(onClick = onPickCacheFolder) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (hasSafFolder) "تغيير مجلد الكاش" else "اختيار مجلد الكاش")
                    }
                }

                if (shizukuStatus == ShizukuStatus.NOT_RUNNING || shizukuStatus == ShizukuStatus.NOT_INSTALLED) {
                    OutlinedButton(onClick = onOpenShizuku) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (shizukuStatus == ShizukuStatus.NOT_RUNNING) "تشغيل Shizuku" else "فتح Shizuku")
                    }
                }
            }

            lastReport?.let { report ->
                if (report.diagnosticSummary.isNotBlank() || report.discoveredFolders.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                            if (report.diagnosticSummary.isNotBlank()) {
                                Text(
                                    text = report.diagnosticSummary,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (report.discoveredFolders.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "المجلدات المقروءة: " + report.discoveredFolders.take(3).joinToString(" | "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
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
                text = "لماذا لم يفتح مدير الملفات مجلد الكاش؟",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "في أندرويد 14 و15 يمنع مدير الملفات العادي إظهار مجلد Android/data، ولذلك عند استخدام Shizuku لا تحتاج لفتح مدير الملفات نهائياً!",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(14.dp))
            HorizontalDivider()
            Spacer(Modifier.height(14.dp))

            Text(
                text = "الخطوات الصحيحة مع Shizuku (لا تفتح مدير الملفات)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "1. تأكد داخل تطبيق Shizuku أنه يعمل (Running).\n2. افتح تيك توك وشاهد 2-3 فيديوهات حتى تُخزّن في الكاش.\n3. افتح TikCacheKeeper واضغط «منح صلاحية Shizuku» ثم وافق.\n4. اضغط «فحص كاش تيك توك عبر Shizuku» — سيسحب المقاطع من cachev2 مباشرة دون أي مدير ملفات.",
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
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    OutlinedButton(onClick = {
                        onDismiss()
                        onPickCacheFolder()
                    }) {
                        Text("اختيار مجلد الكاش")
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
