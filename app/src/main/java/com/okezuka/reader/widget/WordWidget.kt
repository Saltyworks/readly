package com.okezuka.reader.widget

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.okezuka.reader.MainActivity
import com.okezuka.reader.R
import com.okezuka.reader.data.Repo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class WordWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val cards = Repo.cardsFromDisk(context).sortedBy { it.createdAt }
        val prefs = context.getSharedPreferences("okezuka", Context.MODE_PRIVATE)
        val idx = prefs.getInt("widgetIndex", 0)
        val card = if (cards.isEmpty()) null else cards[Math.floorMod(idx, cards.size)]
        provideContent {
            Box(GlanceModifier.fillMaxSize().cornerRadius(22.dp).background(Color(0xFF30302E)).padding(16.dp)
                .clickable(actionStartActivity<MainActivity>())) {
                Column(GlanceModifier.fillMaxSize()) {
                    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Readly", style = TextStyle(color = ColorProvider(Color(0xFFD97757)), fontSize = 12.sp, fontWeight = FontWeight.Medium), modifier = GlanceModifier.defaultWeight())
                        Image(ImageProvider(R.drawable.ic_refresh), "Next word", GlanceModifier.size(22.dp).clickable(actionRunCallback<NextWordAction>()))
                    }
                    Spacer(GlanceModifier.height(8.dp))
                    if (card == null) {
                        Text("Save words while reading to see them here.", style = TextStyle(color = ColorProvider(Color(0xFFC2C0B6)), fontSize = 14.sp))
                    } else {
                        Text(card.word, style = TextStyle(color = ColorProvider(Color(0xFFF5F4EF)), fontSize = 26.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                        Text(card.meaning, style = TextStyle(color = ColorProvider(Color(0xFFC2C0B6)), fontSize = 17.sp), maxLines = 2)
                        if (card.sentence.isNotBlank()) {
                            Spacer(GlanceModifier.height(6.dp))
                            Text(card.sentence, style = TextStyle(color = ColorProvider(Color(0xFF8F8D86)), fontSize = 12.sp), maxLines = 2)
                        }
                    }
                }
            }
        }
    }

    companion object {
        fun refresh(context: Context) {
            CoroutineScope(Dispatchers.Default).launch { runCatching { WordWidget().updateAll(context) } }
        }
    }
}

class NextWordAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val prefs = context.getSharedPreferences("okezuka", Context.MODE_PRIVATE)
        prefs.edit().putInt("widgetIndex", prefs.getInt("widgetIndex", 0) + 1).apply()
        WordWidget().update(context, glanceId)
    }
}

class WordWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WordWidget()
}
