package ci.kalyno.app.ui.explorer

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.ui.components.KalynoCard
import ci.kalyno.app.ui.components.KalynoPill
import ci.kalyno.app.ui.components.ShimmerBlock
import ci.kalyno.app.ui.icons.KalynoSvgIcon
import ci.kalyno.app.ui.theme.KalynoBlue
import ci.kalyno.app.ui.theme.KalynoBlueSoft
import ci.kalyno.app.ui.theme.KalynoMuted
import ci.kalyno.app.ui.theme.KalynoOutline
import ci.kalyno.app.ui.theme.KalynoSurface
import ci.kalyno.app.ui.theme.KalynoText
import java.text.Normalizer
import kotlinx.coroutines.delay

/** Durée du squelette à l'ouverture d'une liste (0 pour le supprimer). */
private const val SKELETON_MS = 450L

private val MARKS = Regex("\\p{Mn}+")

private fun String.searchable(): String =
    Normalizer.normalize(lowercase(), Normalizer.Form.NFD).replace(MARKS, "")

/** Recherche sans tenir compte des majuscules ni des accents. */
fun matchesQuery(query: String, vararg fields: String?): Boolean {
    val q = query.trim().searchable()
    return q.isEmpty() || fields.any { it != null && it.searchable().contains(q) }
}

/** Faux pendant le squelette, puis vrai. Ne rejoue pas au retour d'une rotation. */
@Composable
fun rememberListReady(key: String): Boolean {
    var ready by rememberSaveable(key) { mutableStateOf(SKELETON_MS == 0L) }
    LaunchedEffect(key) {
        if (!ready) {
            delay(SKELETON_MS)
            ready = true
        }
    }
    return ready
}

/** Fondu + petite montée, une seule fois. La place est réservée, la LazyColumn reste paresseuse. */
fun Modifier.listAppear(id: String, index: Int, seen: MutableSet<String>): Modifier = composed {
    val progress = remember(id) { Animatable(if (id in seen) 1f else 0f) }
    LaunchedEffect(id) {
        if (progress.value < 1f) {
            seen.add(id)
            // Cascade sur le premier écran seulement : aucun retard pendant le défilement
            if (index < 6) delay(index * 70L)
            progress.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
        }
    }
    graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 24.dp.toPx()
    }
}

@Composable
fun ListSearchBar(query: String, onQueryChange: (String) -> Unit, placeholder: String) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(KalynoSurface)
            .border(1.dp, KalynoOutline, shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        KalynoSvgIcon(name = "search", size = 18.dp, tint = KalynoMuted)
        Spacer(Modifier.width(12.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) Text(placeholder, color = KalynoMuted, fontSize = 14.sp)
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(color = KalynoText, fontSize = 14.sp),
                cursorBrush = SolidColor(KalynoBlue),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (query.isNotEmpty()) {
            Box(Modifier.clickable { onQueryChange("") }) {
                KalynoSvgIcon(name = "x", size = 18.dp, tint = KalynoMuted, contentDescription = "Effacer")
            }
        }
    }
}

/** Pastilles de filtre ; [selected] vaut null pour « Toutes ». */
@Composable
fun FilterChips(options: List<Pair<String, String>>, selected: String?, onSelect: (String?) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChipItem("Toutes", selected == null) { onSelect(null) }
        options.forEach { (id, label) -> FilterChipItem(label, selected == id) { onSelect(id) } }
    }
}

@Composable
private fun FilterChipItem(label: String, active: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(if (active) KalynoBlue else KalynoSurface)
            .border(1.dp, if (active) KalynoBlue else KalynoOutline, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (active) {
            KalynoSvgIcon(name = "check", size = 14.dp, tint = Color.White)
            Spacer(Modifier.width(6.dp))
        }
        Text(label, color = if (active) Color.White else KalynoText, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** Astuce affichée tant que l'élève n'a pas appuyé sur « Compris ». */
@Composable
fun SearchTip() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("kalyno_tips", Context.MODE_PRIVATE) }
    var visible by remember { mutableStateOf(!prefs.getBoolean("search_tip_seen", false)) }
    AnimatedVisibility(visible = visible) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(KalynoBlueSoft)
                .padding(16.dp)
        ) {
            Text(
                "Tu cherches un cours précis ? Tape le nom d'une leçon ou d'un thème.",
                color = KalynoText,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "Compris",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier
                    .align(Alignment.End)
                    .clip(RoundedCornerShape(12.dp))
                    .background(KalynoBlue)
                    .clickable {
                        prefs.edit().putBoolean("search_tip_seen", true).apply()
                        visible = false
                    }
                    .padding(horizontal = 18.dp, vertical = 9.dp)
            )
        }
    }
}

@Composable
fun ListCardSkeleton() {
    KalynoCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), contentPadding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ShimmerBlock(Modifier.size(48.dp))
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                ShimmerBlock(Modifier.fillMaxWidth(0.8f).height(14.dp))
                Spacer(Modifier.height(8.dp))
                ShimmerBlock(Modifier.fillMaxWidth(0.55f).height(12.dp))
                Spacer(Modifier.height(8.dp))
                ShimmerBlock(Modifier.width(70.dp).height(18.dp))
            }
        }
    }
}

/** Carte de liste commune aux leçons et aux séances. */
@Composable
fun ContentListCard(
    overline: String?,
    title: String,
    meta: String,
    icon: String,
    done: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: String? = null,
    resume: String? = null,
    progress: Float? = null
) {
    KalynoCard(
        modifier = modifier.fillMaxWidth(),
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        contentPadding = 16.dp
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(KalynoBlueSoft),
                contentAlignment = Alignment.Center
            ) {
                KalynoSvgIcon(name = if (done) "check-circle" else icon, size = 22.dp, tint = KalynoBlue)
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                overline?.let {
                    KalynoPill(text = it, fontSize = 11)
                    Spacer(Modifier.height(6.dp))
                }
                Text(
                    title,
                    color = KalynoText,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                if (meta.isNotEmpty()) Text(meta, color = KalynoMuted, fontSize = 12.sp)
                resume?.let { Text(it, color = KalynoBlue, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                badge?.let {
                    Spacer(Modifier.height(6.dp))
                    KalynoPill(text = it, fontSize = 11)
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                progress?.let {
                    ci.kalyno.app.ui.components.KalynoRing(progress = it, diameter = 34.dp, strokeWidth = 4.dp)
                    Spacer(Modifier.height(8.dp))
                }
                KalynoSvgIcon(name = "chevron-right", size = 18.dp, tint = KalynoMuted)
            }
        }
    }
}
