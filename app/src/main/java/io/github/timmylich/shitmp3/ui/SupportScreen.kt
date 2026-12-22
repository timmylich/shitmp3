package io.github.timmylich.shitmp3.ui

import io.github.timmylich.shitmp3.tr

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.github.timmylich.shitmp3.data.Store
import io.github.timmylich.shitmp3.data.pendingMilestone

private const val TRIBUTE_TELEGRAM_URL = "https://t.me/tribute/app?startapp=dRVs"
private const val TRIBUTE_WEB_URL = "https://web.tribute.tg/d/RVs"

private data class Wallet(val name: String, val networks: String, val address: String)

private val WALLETS get() = listOf(
  Wallet("EVM", "Ethereum · BNB Chain · Base · Arbitrum · Optimism · Polygon", "0xe790989b801ddbc706f391b10bec0e6c1a1fd334"),
  Wallet("Solana", "SOL, USDC, USDT", "HJq4ocLn8eua95WKQs82N4hZ2S7VABANefTrSoUqo6rb"),
  Wallet("TRON", "TRX, USDT TRC-20", "TMKejJ5a5unasnZiVZ1Vz8GvkXsDj7mvPE"),
  Wallet("TON", tr("TON · Gram (кошелёк W5)"), "UQCOymZAvj5ho73JlD1s1-qo-pD-bqIQ-H_Y4FEjX7Sp68rI"),
)

@Composable
internal fun SupportButtons(then: () -> Unit = {}) {
  val ctx = LocalContext.current
  PillButton(tr("Поставить звезду на GitHub"), Icons.Rounded.Star, Modifier.fillMaxWidth()) { then(); openUrl(ctx, REPO_URL) }
  PillButton(tr("Пожертвовать"), Icons.Rounded.Favorite, Modifier.fillMaxWidth(), filled = true) { then(); Nav.push(Route.Support) }
  PillButton(tr("Подписаться на канал"), Icons.AutoMirrored.Rounded.Send, Modifier.fillMaxWidth()) { then(); openUrl(ctx, TELEGRAM_URL) }
}

@Composable
fun SupportScreen() {
  val ctx = LocalContext.current
  var copied by remember { mutableStateOf<String?>(null) }
  Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
    Header(tr("Пожертвовать"), back = true)
    Section("Tribute") {
      Text(tr("Карта или звёзды Telegram, разово или ежемесячно."), fontSize = 13.sp, color = Color.White.copy(alpha = 0.6f))
      PillButton(tr("Через Telegram"), Icons.AutoMirrored.Rounded.Send, Modifier.fillMaxWidth(), filled = true) { openUrl(ctx, TRIBUTE_TELEGRAM_URL) }
      PillButton(tr("Через сайт"), Icons.Rounded.Language, Modifier.fillMaxWidth()) { openUrl(ctx, TRIBUTE_WEB_URL) }
    }
    Section(tr("Криптовалюта")) {
      Text(tr("Нажмите на адрес, чтобы скопировать."), fontSize = 13.sp, color = Color.White.copy(alpha = 0.6f))
      for (w in WALLETS) Column(
        Modifier.fillMaxWidth().background(Fill, RoundedCornerShape(14.dp)).clickable {
          (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText(w.name, w.address))
          copied = w.name
        }.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(w.name, Modifier.weight(1f), fontWeight = FontWeight.Bold)
          Icon(Icons.Rounded.ContentCopy, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        }
        Text(w.networks, fontSize = 12.sp, color = Color.White.copy(alpha = 0.55f))
        Text(if (copied == w.name) tr("Скопировано") else w.address, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
      }
      Text(tr("Один EVM-адрес работает во всех EVM-сетях."), fontSize = 11.sp, color = Color.White.copy(alpha = 0.45f))
    }
    BottomSpace()
  }
}

/** Support request on usage-day milestones. */
@Composable
fun DonationPrompt() {
  val d = Store.data
  val milestone = pendingMilestone(d.meta.usageDays.size, d.meta.donationShown) ?: return
  val close = { Store.markDonationShown(milestone) }
  Dialog(onDismissRequest = close) {
    Column(
      Modifier.fillMaxWidth().heightIn(max = 640.dp).background(Color(0xFF242426), RoundedCornerShape(24.dp)).padding(24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Icon(Icons.Rounded.Favorite, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
      Text(tr("Вы слушаете музыку с Shit MP3 уже {0} {1}!", milestone, days(milestone)), fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
      Text(tr("Плеер бесплатный и с открытым кодом. Звезда на GitHub, подписка на канал или донат помогают развивать его дальше."), textAlign = TextAlign.Center, color = Color.White.copy(alpha = 0.7f))
      SupportButtons(close)
      TextAction(tr("Позже"), onClick = close)
    }
  }
}

private fun days(n: Int) = when {
  n % 100 in 11..14 -> tr("дней")
  n % 10 == 1 -> tr("день")
  n % 10 in 2..4 -> tr("дня")
  else -> tr("дней")
}
