package com.example.hidaya_mosque

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class PrayerWidget : GlanceAppWidget() {

    override val sizeMode = androidx.glance.appwidget.SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repository = PrayerRepository(context)
        val data = repository.getCachedPrayerTimes() ?: PrayerTimesToday(emptyList())
        
        val currentTime = LocalTime.now()
        val is24Hour = DateFormat.is24HourFormat(context)
        
        val parseFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
        val displayFormatter = if (is24Hour) {
            DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
        } else {
            DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
        }

        provideContent {
            GlanceTheme {
                WidgetContent(data, currentTime, displayFormatter, parseFormatter)
            }
        }
    }

    @Composable
    private fun WidgetContent(
        data: PrayerTimesToday,
        currentTime: LocalTime,
        displayFormatter: DateTimeFormatter,
        parseFormatter: DateTimeFormatter
    ) {
        val size = LocalSize.current
        
        // Dynamic scaling factor for the TABLE ONLY
        val widthScale = (size.width.value / 240f).coerceIn(0.6f, 1.5f)
        val heightScale = (size.height.value / 180f).coerceIn(0.6f, 1.5f)
        
        // Standard scale based on width
        val standardScale = minOf(widthScale, heightScale)
        
        // Row-based adjustment for table content (to fit 7 rows on Fridays)
        val rowCount = data.prayerTimes.size
        val rowScale = if (rowCount > 6) 0.85f else 1.0f
        
        // Constant sizes for header and footer
        val titleSize = 15.sp
        val headerSize = 13.sp
        val footerSize = 14.sp
        
        // Table content size increased by 0.5sp as requested
        val contentSize = (10.5 * standardScale * rowScale).sp
        val columnWidth = (65 * standardScale * rowScale).dp

        val arabicNames = mapOf(
            "Fajr" to "فجر",
            "Sunrise" to "شروق",
            "Dhuhr" to "ظهر",
            "Asr" to "عصر",
            "Maghrib" to "مغرب",
            "Isha" to "عشاء",
            "Jumua" to "جمعة"
        )

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.widgetBackground)
                .padding(4.dp)
                .clickable(actionRunCallback<RefreshCallback>()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.Top
        ) {
            if (data.prayerTimes.isEmpty()) {
                Box(modifier = GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Open app to load data",
                        style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 12.sp)
                    )
                }
            } else {
                val iqamaTargets = data.prayerTimes.mapNotNull { prayer ->
                    try {
                        if (prayer.iqama != "-") {
                            val time = LocalTime.parse(prayer.iqama.uppercase(), parseFormatter)
                            prayer.name to time
                        } else null
                    } catch (e: Exception) { null }
                }.sortedBy { it.second }
                
                val nextIqamaTarget = iqamaTargets.firstOrNull { it.second.isAfter(currentTime) }

                // Title (Constant size)
                Text(
                    text = "Masjid Al-Hidayah Prayer Times",
                    maxLines = 1,
                    style = TextStyle(
                        fontWeight = FontWeight.Bold,
                        color = GlanceTheme.colors.onSurface,
                        fontSize = titleSize
                    )
                )

                data.lastUpdated?.let {
                    Text(
                        text = "Updated: $it",
                        maxLines = 1,
                        style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 9.sp)
                    )
                }

                Spacer(modifier = GlanceModifier.height(2.dp))

                // Table Container
                Box(modifier = GlanceModifier.fillMaxWidth().defaultWeight().background(GlanceTheme.colors.surfaceVariant)) {
                    LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                        item {
                            Column(modifier = GlanceModifier.fillMaxWidth()) {
                                Row(
                                    modifier = GlanceModifier.fillMaxWidth().background(GlanceTheme.colors.secondaryContainer),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TableCell("Prayer", GlanceModifier.defaultWeight(), isHeader = true, fontSize = headerSize)
                                    VerticalDivider()
                                    TableCell("Azan", GlanceModifier.width(columnWidth), isHeader = true, fontSize = headerSize)
                                    VerticalDivider()
                                    TableCell("Iqama", GlanceModifier.width(columnWidth), isHeader = true, fontSize = headerSize)
                                }
                                HorizontalDivider()
                            }
                        }

                        items(data.prayerTimes) { prayer ->
                            val isNext = nextIqamaTarget != null && prayer.name.equals(nextIqamaTarget.first, ignoreCase = true)
                            val rowBackground = if (isNext) GlanceTheme.colors.primaryContainer else ColorProvider(android.graphics.Color.TRANSPARENT)
                            
                            val azanFormatted = try {
                                LocalTime.parse(prayer.azan.uppercase(), parseFormatter).format(displayFormatter)
                            } catch (e: Exception) { prayer.azan }
                            
                            val iqamaFormatted = if (prayer.iqama == "-") "-" else {
                                try {
                                    LocalTime.parse(prayer.iqama.uppercase(), parseFormatter).format(displayFormatter)
                                } catch (e: Exception) { prayer.iqama }
                            }

                            val arabicName = arabicNames[prayer.name] ?: ""
                            val displayName = if (arabicName.isNotEmpty()) "${prayer.name} ($arabicName)" else prayer.name

                            Column(modifier = GlanceModifier.fillMaxWidth().background(rowBackground)) {
                                Row(
                                    modifier = GlanceModifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TableCell(displayName, GlanceModifier.defaultWeight(), isBold = isNext, fontSize = contentSize)
                                    VerticalDivider()
                                    TableCell(azanFormatted, GlanceModifier.width(columnWidth), isBold = isNext, fontSize = contentSize)
                                    VerticalDivider()
                                    TableCell(iqamaFormatted, GlanceModifier.width(columnWidth), isBold = isNext, fontSize = contentSize)
                                }
                                HorizontalDivider()
                            }
                        }
                    }
                }

                Spacer(modifier = GlanceModifier.height(2.dp))

                // Footer (Constant size)
                if (nextIqamaTarget != null) {
                    val nextIqamaTimeFormatted = nextIqamaTarget.second.format(displayFormatter)
                    Text(
                        text = "Next: ${nextIqamaTarget.first} Iqama @ $nextIqamaTimeFormatted",
                        maxLines = 1,
                        style = TextStyle(
                            fontWeight = FontWeight.Bold,
                            color = GlanceTheme.colors.primary,
                            fontSize = footerSize
                        )
                    )
                } else {
                    Text(
                        text = "Today's prayers completed",
                        maxLines = 1,
                        style = TextStyle(
                            fontWeight = FontWeight.Bold,
                            color = GlanceTheme.colors.onSurface,
                            fontSize = footerSize
                        )
                    )
                }
            }
        }
    }

    @Composable
    private fun TableCell(
        text: String, 
        modifier: GlanceModifier, 
        fontSize: androidx.compose.ui.unit.TextUnit,
        isHeader: Boolean = false, 
        isBold: Boolean = false
    ) {
        Text(
            text = text,
            maxLines = 1,
            modifier = modifier.padding(horizontal = 4.dp, vertical = 1.dp),
            style = TextStyle(
                fontWeight = if (isHeader || isBold) FontWeight.Bold else FontWeight.Normal,
                fontSize = fontSize,
                color = if (isBold && !isHeader) GlanceTheme.colors.onPrimaryContainer else GlanceTheme.colors.onSurface
            )
        )
    }

    @Composable
    private fun VerticalDivider() {
        Spacer(modifier = GlanceModifier.width(1.dp).fillMaxHeight().background(GlanceTheme.colors.outline))
    }

    @Composable
    private fun HorizontalDivider() {
        Spacer(modifier = GlanceModifier.fillMaxWidth().height(1.dp).background(GlanceTheme.colors.outline))
    }
}

class RefreshCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        PrayerWidget().updateAll(context)
    }
}

class PrayerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PrayerWidget()
}
