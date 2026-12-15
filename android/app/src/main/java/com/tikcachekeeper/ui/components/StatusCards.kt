package com.tikcachekeeper.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tikcachekeeper.shizuku.ShizukuStatus

@Composable
fun ShizukuStatusCard(
    status: ShizukuStatus,
    isScanning: Boolean,
    onRequestPermission: () -> Unit,
    onOpenShizuku: () -> Unit,
    onScanNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (title, subtitle, isReady) = when (status) {
        ShizukuStatus.NOT_INSTALLED -> Triple(
            "Shizuku غير مثبت",
            "ثبّت تطبيق Shizuku وفعّله عبر تصحيح أخطاء USB أو اللاسلكي لقراءة مجلد كاش تيك توك.",
            false
        )
        ShizukuStatus.NOT_RUNNING -> Triple(
            "خدمة Shizuku متوقفة",
            "افتح تطبيق Shizuku واضغط Start لتفعيل الخدمة ثم عد إلى هنا.",
            false
        )
        ShizukuStatus.PERMISSION_REQUIRED -> Triple(
            "مطلوب صلاحية Shizuku",
            "Shizuku يعمل الآن. امنح التطبيق صلاحية الوصول لقراءة مجلد Android/data.",
            false
        )
        ShizukuStatus.READY -> Triple(
            "Shizuku متصل ومصرّح له",
            "جاهز لفحص واستخراج الفيديوهات من كاش تيك توك محلياً.",
            true
        )
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = if (isReady) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = if (isReady) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when (status) {
                    ShizukuStatus.READY -> {
                        Button(
                            onClick = onScanNow,
                            enabled = !isScanning
                        ) {
                            if (isScanning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("جاري الفحص...")
                            } else {
                                Icon(Icons.Rounded.FolderCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("فحص الكاش الآن")
                            }
                        }
                    }
                    ShizukuStatus.PERMISSION_REQUIRED -> {
                        Button(onClick = onRequestPermission) {
                            Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("منح صلاحية Shizuku")
                        }
                    }
                    ShizukuStatus.NOT_RUNNING -> {
                        Button(onClick = onOpenShizuku) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("فتح تطبيق Shizuku")
                        }
                    }
                    ShizukuStatus.NOT_INSTALLED -> {
                        OutlinedButton(onClick = onOpenShizuku) {
                            Text("التحقق من التثبيت")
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
                        text = if (enabled) "متتبع المشاهدة مفعّل" else "تفعيل متتبع المشاهدة التلقائي",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (enabled) {
                        "يرصد التصفح النشط في تيك توك (${watchThresholdSeconds} ث) لنقل الفيديوهات تلقائياً."
                    } else {
                        "فعّل خدمة «TikCacheKeeper» من إعدادات إمكانية الوصول لفرز الفيديوهات تلقائياً."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!enabled) {
                Spacer(Modifier.width(8.dp))
                OutlinedButton(onClick = onOpenSettings) {
                    Text("الإعدادات")
                }
            }
        }
    }
}
