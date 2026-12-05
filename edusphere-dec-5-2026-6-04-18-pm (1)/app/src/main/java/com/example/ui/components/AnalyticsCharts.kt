package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AttendanceRecord
import com.example.data.AttendanceStatus
import com.example.data.LostFoundItem
import com.example.data.LostFoundStatus
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.EmeraldSuccess
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private data class ChartBucket(
    val label: String,
    val presentPct: Float,
    val totalCount: Int
)

@Composable
fun WeeklyAttendanceChartCard(
    attendance: List<AttendanceRecord>,
    modifier: Modifier = Modifier
) {
    val buckets = remember(attendance) { buildWeeklyBuckets(attendance) }
    val primaryColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val accentColor = EmeraldSuccess

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Weekly Attendance (7 Days)", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "${attendance.size} total logs",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.height(12.dp))

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
            ) {
                val barCount = buckets.size.coerceAtLeast(1)
                val slotWidth = size.width / barCount
                val barWidth = (slotWidth * 0.44f).coerceAtMost(36.dp.toPx())
                val maxBarHeight = size.height - 12.dp.toPx()

                buckets.forEachIndexed { idx, bucket ->
                    val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                    // Track bar
                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset(left, 6.dp.toPx()),
                        size = Size(barWidth, maxBarHeight),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                    val filledHeight = if (bucket.totalCount > 0) {
                        (maxBarHeight * bucket.presentPct.coerceIn(0.08f, 1f))
                    } else {
                        0f
                    }
                    if (filledHeight > 0f) {
                        drawRoundRect(
                            color = if (bucket.presentPct >= 0.8f) accentColor else primaryColor,
                            topLeft = Offset(left, 6.dp.toPx() + (maxBarHeight - filledHeight)),
                            size = Size(barWidth, filledHeight),
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.SpaceAround,
                modifier = Modifier.fillMaxWidth()
            ) {
                buckets.forEach { b ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (b.totalCount > 0) "${(b.presentPct * 100).toInt()}%" else "—",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = b.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MonthlyAttendanceTrendCard(
    attendance: List<AttendanceRecord>,
    modifier: Modifier = Modifier
) {
    val weekBuckets = remember(attendance) { buildFourWeekBuckets(attendance) }
    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Monthly Attendance Trend (4 Weeks)", style = MaterialTheme.typography.titleSmall)
                val avgPct = if (attendance.isEmpty()) 0 else {
                    (attendance.count { it.parsedStatus != AttendanceStatus.ABSENT } * 100) / attendance.size
                }
                Text(
                    text = "Avg $avgPct%",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = EmeraldSuccess
                )
            }
            Spacer(modifier = Modifier.height(12.dp))

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
            ) {
                val padX = 18.dp.toPx()
                val padY = 12.dp.toPx()
                val usableW = (size.width - padX * 2).coerceAtLeast(1f)
                val usableH = (size.height - padY * 2).coerceAtLeast(1f)

                // Horizontal reference grid lines (0%, 50%, 100%)
                listOf(0f, 0.5f, 1f).forEach { frac ->
                    val y = padY + usableH * (1f - frac)
                    drawLine(
                        color = gridColor.copy(alpha = 0.5f),
                        start = Offset(padX, y),
                        end = Offset(size.width - padX, y),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                val stepX = usableW / (weekBuckets.size - 1).coerceAtLeast(1)
                val points = weekBuckets.mapIndexed { idx, bucket ->
                    val pct = if (bucket.totalCount > 0) bucket.presentPct else 0f
                    Offset(
                        x = padX + idx * stepX,
                        y = padY + usableH * (1f - pct.coerceIn(0f, 1f))
                    )
                }

                if (points.size >= 2) {
                    val areaPath = Path().apply {
                        moveTo(points.first().x, padY + usableH)
                        points.forEach { pt -> lineTo(pt.x, pt.y) }
                        lineTo(points.last().x, padY + usableH)
                        close()
                    }
                    drawPath(
                        path = areaPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(lineColor.copy(alpha = 0.28f), Color.Transparent),
                            startY = padY,
                            endY = padY + usableH
                        )
                    )

                    val strokePath = Path().apply {
                        moveTo(points.first().x, points.first().y)
                        for (i in 1 until points.size) {
                            lineTo(points[i].x, points[i].y)
                        }
                    }
                    drawPath(
                        path = strokePath,
                        color = lineColor,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                points.forEachIndexed { idx, pt ->
                    val active = weekBuckets[idx].totalCount > 0
                    drawCircle(
                        color = if (active) lineColor else gridColor,
                        radius = 5.dp.toPx(),
                        center = pt
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 2.dp.toPx(),
                        center = pt
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                weekBuckets.forEach { wb ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = wb.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (wb.totalCount > 0) "${(wb.presentPct * 100).toInt()}%" else "No data",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LostFoundAnalyticsCard(
    items: List<LostFoundItem>,
    modifier: Modifier = Modifier
) {
    val lostCount = items.count { it.parsedStatus == LostFoundStatus.LOST }
    val foundCount = items.count { it.parsedStatus == LostFoundStatus.FOUND }
    val claimedCount = items.count { it.parsedStatus == LostFoundStatus.CLAIMED }
    val returnedCount = items.count { it.parsedStatus == LostFoundStatus.RETURNED }
    val total = items.size.coerceAtLeast(1)

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Lost & Found Status Breakdown", style = MaterialTheme.typography.titleSmall)
                Text("${items.size} reports", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            if (items.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    if (lostCount > 0) {
                        Box(modifier = Modifier.weight(lostCount.toFloat() / total).height(10.dp).background(CrimsonAlert))
                    }
                    if (foundCount > 0) {
                        Box(modifier = Modifier.weight(foundCount.toFloat() / total).height(10.dp).background(AmberTertiary))
                    }
                    if (claimedCount > 0) {
                        Box(modifier = Modifier.weight(claimedCount.toFloat() / total).height(10.dp).background(CyanSecondary))
                    }
                    if (returnedCount > 0) {
                        Box(modifier = Modifier.weight(returnedCount.toFloat() / total).height(10.dp).background(EmeraldSuccess))
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                StatusLegendPill("Lost", lostCount, CrimsonAlert)
                StatusLegendPill("Found", foundCount, AmberTertiary)
                StatusLegendPill("Claimed", claimedCount, CyanSecondary)
                StatusLegendPill("Returned", returnedCount, EmeraldSuccess)
            }
        }
    }
}

@Composable
private fun StatusLegendPill(label: String, count: Int, dotColor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = "$label ($count)",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun buildWeeklyBuckets(records: List<AttendanceRecord>): List<ChartBucket> {
    val prefixFmt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    val dayFmt = SimpleDateFormat("EEE", Locale.getDefault())
    return (6 downTo 0).map { daysAgo ->
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -daysAgo)
        val prefix = prefixFmt.format(cal.time)
        val dayRecords = records.filter { rec ->
            val createdStr = rec.createdAt?.toDate()?.let { prefixFmt.format(it) }
            rec.dateLabel.startsWith(prefix) || createdStr == prefix
        }
        val present = dayRecords.count { it.parsedStatus != AttendanceStatus.ABSENT }
        val pct = if (dayRecords.isEmpty()) 0f else present.toFloat() / dayRecords.size.toFloat()
        ChartBucket(
            label = dayFmt.format(cal.time),
            presentPct = pct,
            totalCount = dayRecords.size
        )
    }
}

private fun buildFourWeekBuckets(records: List<AttendanceRecord>): List<ChartBucket> {
    val prefixFmt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    val nowCal = Calendar.getInstance()
    return (3 downTo 0).map { weeksAgo ->
        val startCal = (nowCal.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, -(weeksAgo * 7 + 6))
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
        }
        val endCal = (nowCal.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, -(weeksAgo * 7))
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
        }
        val startMs = startCal.timeInMillis
        val endMs = endCal.timeInMillis
        val weekRecords = records.filter { rec ->
            val ts = rec.createdAt?.toDate()?.time
            if (ts != null) {
                ts in startMs..endMs
            } else {
                val datePart = rec.dateLabel.take(10)
                val parsed = runCatching { prefixFmt.parse(datePart)?.time }.getOrNull()
                parsed != null && parsed in startMs..endMs
            }
        }
        val present = weekRecords.count { it.parsedStatus != AttendanceStatus.ABSENT }
        val pct = if (weekRecords.isEmpty()) 0f else present.toFloat() / weekRecords.size.toFloat()
        ChartBucket(
            label = if (weeksAgo == 0) "This Wk" else "Wk -${weeksAgo}",
            presentPct = pct,
            totalCount = weekRecords.size
        )
    }
}
