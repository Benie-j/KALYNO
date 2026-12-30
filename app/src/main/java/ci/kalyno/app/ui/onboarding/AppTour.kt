package ci.kalyno.app.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.border
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import ci.kalyno.app.ui.components.ConfettiBurst
import kotlin.math.absoluteValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.ui.components.KalynoPrimaryButton
import ci.kalyno.app.ui.components.bouncyClick
import ci.kalyno.app.ui.icons.KalynoSvgIcon
import ci.kalyno.app.ui.main.BottomBarItem
import ci.kalyno.app.ui.main.KalynoBottomBar
import ci.kalyno.app.ui.theme.*
import kotlinx.coroutines.launch

/** [tab] : onglet de la barre du bas où se trouve la fonctionnalité présentée. */
private data class TourStep(val tab: Int, val title: String, val text: String)

private val TOUR_STEPS = listOf(
    TourStep(0, "Ton point de départ", "Sur l'Accueil, retrouve ta série, tes révisions urgentes et la dernière leçon ouverte."),
    TourStep(1, "Le Dojo entraîne ta mémoire", "Les cartes reviennent au bon moment, juste avant que tu les oublies."),
    TourStep(2, "Des exercices à la demande", "Choisis ta matière et ta leçon, et KALYNO prépare tes exercices."),
    TourStep(3, "Tes cours, clairs et posés", "Lis tes leçons à ton rythme, avec les formules et les figures."),
    TourStep(3, "Explique à KALYNO", "Une leçon terminée ? Explique-la à voix haute pour vérifier que tu l'as comprise."),
    TourStep(4, "Suis tes progrès", "Dans ton Profil : notions maîtrisées, paliers de série et rappels.")
)

/** Couleur de la scène de chaque étape. */
@Composable
private fun stageColor(index: Int): Color = when (index) {
    0 -> KalynoBlue
    1 -> KalynoPurple
    2 -> KalynoGreen
    3 -> Color(0xFF14213D)
    4 -> KalynoLightBlue
    else -> KalynoBlue
}

/**
 * Visite guidée affichée par-dessus l'Accueil : une scène par fonctionnalité, avec une petite action
 * à essayer. « Sauter » et « Commencer » la terminent.
 */
@Composable
fun AppTour(
    nickname: String,
    tabs: List<BottomBarItem>,
    initialPage: Int,
    onPageChange: (Int) -> Unit,
    onFinish: () -> Unit
) {
    val pager = rememberPagerState(initialPage = initialPage.coerceIn(0, TOUR_STEPS.lastIndex)) { TOUR_STEPS.size }
    val scope = rememberCoroutineScope()
    val page = pager.currentPage
    val last = page == TOUR_STEPS.lastIndex
    // Un bit par étape : son action a été essayée (le segment passe à l'orange)
    var tried by rememberSaveable { mutableStateOf(0) }
    fun goTo(target: Int) {
        scope.launch { pager.animateScrollToPage(target.coerceIn(0, TOUR_STEPS.lastIndex)) }
    }
    LaunchedEffect(page) { onPageChange(page) }
    BackHandler(enabled = page > 0) { goTo(page - 1) }

    // La teinte du fond suit le doigt d'une étape à l'autre
    val position = (page + pager.currentPageOffsetFraction).coerceIn(0f, TOUR_STEPS.lastIndex.toFloat())
    val from = position.toInt()
    val accent = lerp(stageColor(from), stageColor((from + 1).coerceAtMost(TOUR_STEPS.lastIndex)), position - from)

    Surface(Modifier.fillMaxSize(), color = lerp(KalynoBackground, accent, 0.07f)) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 520.dp).fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("KALYNO", color = KalynoText, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onFinish) { Text("Sauter", color = KalynoMuted, fontWeight = FontWeight.Bold) }
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 24.dp)
                        .semantics { contentDescription = "Étape ${page + 1} sur ${TOUR_STEPS.size}" },
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    repeat(TOUR_STEPS.size) { i ->
                        val color by animateColorAsState(
                            when {
                                tried and (1 shl i) != 0 -> KalynoLightBlue
                                i <= page -> KalynoText
                                else -> KalynoOutline
                            }, label = "step"
                        )
                        val height by animateDpAsState(if (i == page) 8.dp else 5.dp, label = "stepHeight")
                        Box(Modifier.weight(1f).height(8.dp), contentAlignment = Alignment.Center) {
                            Box(Modifier.fillMaxWidth().height(height).clip(CircleShape).background(color))
                        }
                    }
                }

                HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { index ->
                    val step = TOUR_STEPS[index]
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            Modifier.fillMaxWidth().heightIn(min = 310.dp)
                                .clip(RoundedCornerShape(32.dp)).background(stageColor(index)).padding(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            // Profondeur : le contenu glisse et rétrécit un peu plus vite que la scène
                            Column(
                                Modifier.fillMaxWidth().graphicsLayer {
                                    val off = (pager.currentPage - index) + pager.currentPageOffsetFraction
                                    translationX = -off * size.width * 0.35f
                                    val s = 1f - off.absoluteValue.coerceAtMost(1f) * 0.15f
                                    scaleX = s
                                    scaleY = s
                                },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Scene(index, confetti = index == page) { tried = tried or (1 shl index) }
                            }
                        }
                        Text(
                            if (index == 0) "Salut $nickname !" else step.title,
                            color = KalynoText, fontSize = 26.sp, lineHeight = 32.sp,
                            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
                        )
                        Text(
                            step.text, color = KalynoMuted, fontSize = 15.sp, lineHeight = 22.sp,
                            textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                }

                KalynoBottomBar(
                    items = tabs,
                    selected = TOUR_STEPS[page].tab,
                    onSelect = { tab -> goTo(TOUR_STEPS.indexOfFirst { it.tab == tab }) }
                )
                Row(
                    Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (page > 0) {
                        TextButton(onClick = { goTo(page - 1) }) {
                            Text("Retour", color = KalynoMuted, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(12.dp))
                    }
                    KalynoPrimaryButton(
                        label = if (last) "Commencer" else "Suivant",
                        onClick = { if (last) onFinish() else goTo(page + 1) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/** La scène jouable d'une étape. Les contenus sont des exemples, pas les données de l'élève. */
@Composable
private fun ColumnScope.Scene(index: Int, confetti: Boolean, onTried: () -> Unit) {
    when (index) {
        0 -> {
            var lit by rememberSaveable { mutableStateOf(false) }
            val flame by animateFloatAsState(
                if (lit) 1.25f else 1f, spring(dampingRatio = 0.35f, stiffness = 250f), label = "flame"
            )
            Box(
                Modifier.size(128.dp).graphicsLayer { scaleX = flame; scaleY = flame }
                    .bouncyClick(CircleShape) { lit = true; onTried() }
                    .background(if (lit) KalynoLightBlue else Color.White.copy(alpha = 0.18f))
                    .semantics { contentDescription = "Allumer la flamme" },
                contentAlignment = Alignment.Center
            ) { KalynoSvgIcon("flame", 72.dp, Color.White) }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("L", "M", "M", "J", "V", "S", "D").forEachIndexed { i, day ->
                    val on = lit && i == 0
                    Box(
                        Modifier.size(32.dp).clip(CircleShape)
                            .background(if (on) KalynoLightBlue else Color.White.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) { Text(day, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                }
            }
            Hint(if (lit) "Premier jour allumé. Reviens demain !" else "Touche la flamme")
        }
        1 -> {
            var flipped by rememberSaveable { mutableStateOf(false) }
            var answer by rememberSaveable { mutableStateOf("") }
            val angle by animateFloatAsState(if (flipped) 180f else 0f, tween(500), label = "flip")
            Box(
                Modifier.fillMaxWidth().height(160.dp)
                    .graphicsLayer { rotationY = angle; cameraDistance = 14f * density }
                    .bouncyClick(RoundedCornerShape(24.dp)) { flipped = !flipped }
                    .background(KalynoSurface),
                contentAlignment = Alignment.Center
            ) {
                // La face arrière est retournée une seconde fois pour rester lisible
                Text(
                    if (angle > 90f) "56" else "7 × 8 = ?",
                    color = KalynoText, fontSize = 38.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.graphicsLayer { rotationY = if (angle > 90f) 180f else 0f }
                )
            }
            if (flipped) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Choice("Je savais", answer == "oui") { answer = "oui"; onTried() }
                Choice("Oublié", answer == "non") { answer = "non"; onTried() }
            }
            Hint(
                when {
                    answer == "oui" -> "Bien joué : elle reviendra plus tard."
                    answer == "non" -> "Pas grave : elle reviendra plus tôt."
                    flipped -> "Alors, tu le savais ?"
                    else -> "Touche la carte pour la retourner"
                }
            )
        }
        2 -> {
            var subject by rememberSaveable { mutableStateOf("") }
            var picked by rememberSaveable { mutableStateOf("") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Maths", "SVT", "Anglais").forEach {
                    Choice(it, subject == it) { subject = it; picked = "" }
                }
            }
            AnimatedVisibility(visible = subject.isNotEmpty()) {
                val (question, options) = when (subject) {
                    "SVT" -> "Où se trouve l'ADN d'une cellule animale, surtout ?" to listOf("Noyau", "Membrane")
                    "Anglais" -> "Prétérit de « go » ?" to listOf("went", "goed")
                    else -> "Dérivée de x² ?" to listOf("2x", "x")
                }
                Panel {
                    Text(question, color = KalynoText, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    options.forEachIndexed { i, option ->
                        val chosen = picked == option
                        val tone = if (i == 0) KalynoCorrectSoft else KalynoRetrySoft
                        Text(
                            option, color = KalynoText, fontSize = 15.sp,
                            modifier = Modifier.fillMaxWidth()
                                .bouncyClick(RoundedCornerShape(14.dp)) { picked = option; onTried() }
                                .background(if (chosen) tone else KalynoSurfaceVariant)
                                .padding(14.dp)
                        )
                    }
                }
            }
            Hint(
                when {
                    subject.isEmpty() -> "Choisis une matière"
                    picked.isEmpty() -> "Réponds à l'exemple"
                    picked in listOf("Noyau", "went", "2x") -> "Exact !"
                    else -> "Presque : essaie l'autre."
                }
            )
        }
        3 -> {
            var big by rememberSaveable { mutableStateOf(false) }
            var sepia by rememberSaveable { mutableStateOf(false) }
            val paper by animateColorAsState(if (sepia) Color(0xFFF4ECD8) else Color.White, label = "paper")
            val textSize by animateFloatAsState(if (big) 21f else 15f, label = "textSize")
            Column(
                Modifier.fillMaxWidth().animateContentSize().clip(RoundedCornerShape(20.dp))
                    .background(paper).padding(18.dp)
            ) {
                Text(
                    "La photosynthèse permet aux plantes de fabriquer leur matière grâce à la lumière.",
                    color = Color(0xFF14213D), fontSize = textSize.sp, lineHeight = (textSize * 1.5f).sp
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Choice("Texte plus grand", big) { big = !big; onTried() }
                Choice("Sépia", sepia) { sepia = !sepia; onTried() }
            }
            Hint("Règle la page à ton goût")
        }
        4 -> {
            var talking by rememberSaveable { mutableStateOf(false) }
            Box(
                Modifier.size(96.dp).bouncyClick(CircleShape) { talking = !talking; onTried() }
                    .background(Color.White)
                    .semantics { contentDescription = "Simuler le micro" },
                contentAlignment = Alignment.Center
            ) { KalynoSvgIcon(if (talking) "check" else "message-circle", 44.dp, KalynoLightBlue) }
            if (talking) Wave()
            AnimatedVisibility(visible = talking) {
                Panel { Text("« Je t'écoute. Explique-moi avec tes mots ! »", color = KalynoText, fontSize = 15.sp) }
            }
            Hint(if (talking) "Ceci est une démo : ton micro reste coupé" else "Touche le bouton pour voir")
        }
        else -> {
            Box(contentAlignment = Alignment.Center) {
                SummitIllustration(Modifier.fillMaxWidth().aspectRatio(380f / 300f))
                if (confetti) ConfettiBurst(Modifier.matchParentSize())
            }
            Hint("Ton sommet t'attend")
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.22f))
            .padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label, color = if (selected) Color(0xFF14213D) else Color.White,
        fontSize = 14.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.bouncyClick(CircleShape, onClick = onClick)
            .background(if (selected) Color.White else Color.Transparent)
            .border(2.dp, Color.White, CircleShape)
            .padding(horizontal = 18.dp, vertical = 11.dp)
    )
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(KalynoSurface).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp), content = content
    )
}

/** Onde sonore : composée seulement pendant la démo du micro. */
@Composable
private fun Wave() {
    val loop = rememberInfiniteTransition(label = "wave")
    Row(
        Modifier.height(48.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        repeat(11) { i ->
            val level by loop.animateFloat(
                0.2f, 1f,
                infiniteRepeatable(tween(350 + (i % 4) * 110), RepeatMode.Reverse),
                label = "bar$i"
            )
            Box(Modifier.width(6.dp).fillMaxHeight(level).clip(CircleShape).background(Color.White))
        }
    }
}
