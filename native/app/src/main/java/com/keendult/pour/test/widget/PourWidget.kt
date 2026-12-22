package com.keendult.pour.test.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.keendult.pour.test.MainActivity
import com.keendult.pour.test.PourApp
import com.keendult.pour.test.R
import com.keendult.pour.test.data.Record
import com.keendult.pour.test.data.clock
import com.keendult.pour.test.data.g
import com.keendult.pour.test.ui.day

/** 홈 화면 위젯: 마지막 추출 + 저울 바로 열기 */
class PourWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val recs = (context.applicationContext as PourApp).records
        recs.load()
        provideContent {
            val list by recs.list.collectAsState()
            WidgetBody(list.firstOrNull())
        }
    }
}

class PourWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PourWidget()
}

private val txt = ColorProvider(Color(0xFF0A0C0F), Color(0xFFEEF1F5))
private val sub = ColorProvider(Color(0xFF4A5260), Color(0xFFA3ADBB))
private val ink = ColorProvider(Color(0xFF14171C), Color(0xFF14171C))

@Composable
fun WidgetBody(last: Record?) {
    val open = actionStartActivity(Intent(LocalContext.current, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
    val small = LocalSize.current.width < 170.dp
    val box = GlanceModifier.fillMaxSize().background(ImageProvider(R.drawable.w_card)).clickable(open).padding(14.dp)
    if (small) Column(box, verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally) {
        Go(48)
        Spacer(GlanceModifier.height(6.dp))
        Text(last?.let { "${it.water.g()}g · ${clock(it.seconds)}" } ?: "저울 열기", style = TextStyle(txt, 13.sp, FontWeight.Medium), maxLines = 1)
    } else Row(box, verticalAlignment = Alignment.CenterVertically) {
        Column(GlanceModifier.defaultWeight()) {
            Text(if (last == null) "POUR" else "마지막 추출", style = TextStyle(sub, 12.sp), maxLines = 1)
            Text(last?.let { "${it.water.g()}g · ${clock(it.seconds)}" } ?: "저울 열기", style = TextStyle(txt, 20.sp, FontWeight.Bold), maxLines = 1)
            Text(last?.let { day(it.date) } ?: "누르면 저울 화면이 열려요", style = TextStyle(sub, 12.sp), maxLines = 1)
        }
        Spacer(GlanceModifier.width(10.dp))
        Go(56)
    }
}

@Composable
private fun Go(size: Int) = Box(GlanceModifier.size(size.dp).background(ImageProvider(R.drawable.w_go)), Alignment.Center) {
    Image(ImageProvider(R.drawable.ic_scale), "저울 열기", GlanceModifier.size((size / 2).dp), colorFilter = ColorFilter.tint(ink))
}
