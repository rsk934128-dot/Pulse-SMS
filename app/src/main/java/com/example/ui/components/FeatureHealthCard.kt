package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.DeviceFeatureHealthSnapshot
import com.example.data.repository.FeatureHealthStatus

@Composable
fun FeatureHealthCenterCard(
    snapshot: DeviceFeatureHealthSnapshot,
    language: String,
    compact: Boolean = false,
    onFixFeature: (String) -> Unit,
    onResyncAll: () -> Unit,
    testTagPrefix: String = if (compact) "sidebar_health" else "websync_health"
) {
    val isBn = language == "BN"
    val blockedItems = remember(snapshot.items) { snapshot.items.filter { !it.ready } }
    val allReady = blockedItems.isEmpty() && snapshot.totalCount > 0

    var expanded by remember(compact, allReady) {
        mutableStateOf(if (compact) !allReady else true)
    }
    var showAllInCompact by remember { mutableStateOf(false) }

    val cardBg = if (allReady) {
        Color(0xFFECFDF5)
    } else {
        Color(0xFFFFFBEB)
    }
    val cardBorder = if (allReady) {
        Color(0xFF10B981).copy(alpha = 0.45f)
    } else {
        Color(0xFFF59E0B).copy(alpha = 0.65f)
    }
    val accentColor = if (allReady) Color(0xFF059669) else Color(0xFFD97706)

    Card(
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = BorderStroke(1.dp, cardBorder),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { expanded = !expanded }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (allReady) Icons.Default.CheckCircle else Icons.Default.Warning,
                            contentDescription = if (allReady) {
                                if (isBn) "সব প্রোগ্রাম সচল" else "All programs connected"
                            } else {
                                if (isBn) "সংযোগ সমস্যা শনাক্ত হয়েছে" else "Connection issues detected"
                            },
                            tint = accentColor,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (allReady) {
                                if (isBn) "🟢 ${snapshot.readyCount}/${snapshot.totalCount} প্রোগ্রাম সচল (আনলিমিটেড)"
                                else "🟢 ${snapshot.readyCount}/${snapshot.totalCount} Programs Active"
                            } else {
                                if (isBn) "⚠️ ${blockedItems.size}টি প্রোগ্রামে সংযোগ বাকি"
                                else "⚠️ ${blockedItems.size} Program(s) Need Setup"
                            },
                            fontSize = if (compact) 13.sp else 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (allReady) Color(0xFF065F46) else Color(0xFF92400E),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (allReady) {
                                if (isBn) "সব ফিচার ওয়েবসাইটে লাইভ ও ফ্রি কানেক্টেড"
                                else "All features connected & live on website"
                            } else {
                                if (isBn) "নিচে ১ ট্যাপে ঠিক করলেই ওয়েবসাইটে অটো কানেক্ট হবে"
                                else "Fix below in 1 tap — website auto-connects immediately"
                            },
                            fontSize = 11.sp,
                            color = if (allReady) Color(0xFF047857) else Color(0xFFB45309),
                            lineHeight = 14.sp
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) {
                        if (isBn) "সংকুচিত করুন" else "Collapse"
                    } else {
                        if (isBn) "বিস্তারিত দেখুন" else "Expand"
                    },
                    tint = accentColor
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    val itemsToDisplay: List<FeatureHealthStatus> = if (compact && !showAllInCompact && !allReady) {
                        blockedItems
                    } else {
                        snapshot.items
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsToDisplay.forEach { item ->
                            FeatureHealthItemRow(
                                item = item,
                                isBn = isBn,
                                compact = compact,
                                testTagPrefix = testTagPrefix,
                                onFix = { onFixFeature(item.key) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onResyncAll,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("${testTagPrefix}_resync_all_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isBn) "সব প্রোগ্রাম রি-চেক ও সিঙ্ক" else "Re-check & Sync All",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = accentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (compact && !allReady) {
                            OutlinedButton(
                                onClick = { showAllInCompact = !showAllInCompact },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("${testTagPrefix}_toggle_all_button")
                            ) {
                                Text(
                                    text = if (showAllInCompact) {
                                        if (isBn) "সমস্যা (${blockedItems.size})" else "Issues (${blockedItems.size})"
                                    } else {
                                        if (isBn) "সব (${snapshot.totalCount})" else "All (${snapshot.totalCount})"
                                    },
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = accentColor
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
private fun FeatureHealthItemRow(
    item: FeatureHealthStatus,
    isBn: Boolean,
    compact: Boolean,
    testTagPrefix: String,
    onFix: () -> Unit
) {
    val rowBg = if (item.ready) Color.White.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.94f)
    val rowBorder = if (item.ready) {
        Color(0xFF10B981).copy(alpha = 0.28f)
    } else {
        Color(0xFFF59E0B).copy(alpha = 0.55f)
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = rowBg,
        border = BorderStroke(1.dp, rowBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_item_${item.key}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(if (item.ready) Color(0xFF10B981) else Color(0xFFF59E0B))
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isBn) item.titleBn else item.titleEn,
                        fontSize = if (compact) 12.sp else 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isBn) item.reasonBn else item.reasonEn,
                        fontSize = 11.sp,
                        color = if (item.ready) Color(0xFF047857) else Color(0xFF92400E),
                        lineHeight = 14.sp,
                        maxLines = if (compact) 2 else 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!item.ready) {
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onFix,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFD97706),
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("${testTagPrefix}_fix_${item.key}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Build,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isBn) "ঠিক করুন" else "Fix",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isBn) "সচল" else "OK",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF059669),
                    modifier = Modifier.padding(horizontal = 6.dp)
                )
            }
        }
    }
}
