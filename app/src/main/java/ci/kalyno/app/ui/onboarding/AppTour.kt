@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package ci.kalyno.app.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.ui.components.KalynoCard
import ci.kalyno.app.ui.components.KalynoPrimaryButton
import ci.kalyno.app.ui.components.KalynoProgressBar
import ci.kalyno.app.ui.theme.*
import kotlin.math.roundToInt

/** Positions à l'écran des vrais éléments que la visite met en lumière. */
class TourTargets {
    val rects = mutableStateMapOf<String, Rect>()
    var current by mutableStateOf<String?>(null)
}

val LocalTourTargets = staticCompositionLocalOf<TourTargets?> { null }

/** Déclare un élément que la visite peut pointer. Sans effet hors de la visite. */
fun Modifier.tourTarget(key: String): Modifier = composed {
    val targets = LocalTourTargets.current ?: return@composed Modifier
    val requester = remember { BringIntoViewRequester() }
    // Petit écran : on fait défiler jusqu'à l'élément expliqué
    LaunchedEffect(targets.current) { if (targets.current == key) requester.bringIntoView() }
    Modifier
        .bringIntoViewRequester(requester)
        .onGloballyPositioned {
            val bounds = it.boundsInRoot()
            if (!bounds.isEmpty) targets.rects[key] = bounds
        }
}

/** [tab] : onglet affiché derrière la bulle. [optional] : étape ignorée si l'élément n'existe pas. */
private data class TourStep(
    val key: String?,
    val tab: Int,
    val title: String,
    val body: String,
    val tip: String,
    val optional: Boolean = false
)

private val TOUR_STEPS = listOf(
    TourStep(null, 0, "Bienvenue sur KALYNO",
        "On fait le tour de ton espace, directement sur tes écrans. KALYNO t'aide à préparer ton examen ou ton concours.",
        "Tu peux quitter avec « Sauter » et revoir la visite depuis Profil, puis Paramètres."),
    TourStep("sun", 0, "Ton soleil du jour",
        "Il compte tes jours d'affilée. Il monte quand ta journée est validée : une session ou une leçon suffit.",
        "Touche-le pour voir le détail de ta série."),
    TourStep("session", 0, "Ta session du jour",
        "Ce bloc te dit quoi faire maintenant : réviser les notions qui t'attendent, reprendre ta dernière leçon ou en ouvrir une nouvelle.",
        "Un doute ? Commence toujours par son bouton."),
    TourStep("exam", 0, "Le compte à rebours",
        "Il affiche le nombre de jours avant les épreuves.", "La date est publiée par l'équipe KALYNO.", true),
    TourStep("progress", 0, "Ma progression",
        "Tes cartes maîtrisées et ta rétention, c'est-à-dire la part de ce que ta mémoire retient encore.",
        "Touche ce bloc pour ouvrir ton historique."),
    TourStep("quote", 0, "La citation",
        "Une petite dose de motivation.", "Tu peux en changer, la garder en favori ou la partager.", true),
    TourStep("tab1", 1, "Le Dojo : questions de cours",
        "Il t'interroge sur tes leçons : définitions, listes à citer, règles. Chaque question revient avant que tu l'oublies.",
        "D'abord en QCM, puis certaines réponses courtes sont à écrire. Les questions se débloquent avec les leçons terminées."),
    TourStep("tab2", 2, "Les exercices",
        "Tu demandes de nouveaux exercices quand tu veux : choisis la matière, la leçon et la séance.",
        "Il faut être connecté à internet pour les générer."),
    TourStep("tab3", 3, "Les cours",
        "Tes matières, puis les leçons à suivre pas à pas. Touche « Terminer » à la fin d'une leçon.",
        "Après une leçon terminée, essaie « Explique à KALYNO » : tu lui expliques à voix haute et reçois un bilan."),
    TourStep("tab4", 4, "Ton profil",
        "Ton pseudo, ta classe ou ton concours, tes rappels, ta progression et l'aide.",
        "Pense à régler tes rappels d'étude dans Paramètres.")
)

/** Visite en bulles : l'appli reste visible, seul l'élément expliqué est éclairé. */
@Composable
fun AppTour(
    targets: TourTargets,
    initialPage: Int,
    onPageChange: (Int) -> Unit,
    onShowTab: (Int) -> Unit,
    onFinish: () -> Unit
) {
    val steps = TOUR_STEPS.filter { !it.optional || targets.rects.containsKey(it.key) }
    var page by remember { mutableIntStateOf(initialPage) }
    val index = page.coerceIn(0, steps.lastIndex)
    val step = steps[index]
    val last = index == steps.lastIndex

    LaunchedEffect(step.key, step.tab) {
        onShowTab(step.tab)
        targets.current = step.key
        onPageChange(index)
    }
    BackHandler(enabled = index > 0) { page = index - 1 }

    var origin by remember { mutableStateOf(Offset.Zero) }
    var cardHeight by remember { mutableIntStateOf(0) }
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .onGloballyPositioned { origin = it.positionInRoot() }
            // Les touchers ne traversent pas : on suit la visite sans rien déclencher par erreur
            .pointerInput(Unit) { detectTapGestures { } }
    ) {
        val density = LocalDensity.current
        val cardMaxHeight = maxHeight * 0.55f
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        val margin = with(density) { 6.dp.toPx() }
        val target = step.key?.let { targets.rects[it] }?.translate(-origin)?.inflate(margin)
        val hole by animateRectAsState(
            target ?: Rect(width / 2f, height / 2f, width / 2f, height / 2f), tween(350), label = "hole"
        )
        // Voile plus léger sur les autres onglets, pour voir l'écran dont on parle
        val veil = if (step.tab == 0) 0.72f else 0.5f

        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            drawRect(Color(0xFF0A1224).copy(alpha = veil))
            if (target != null) {
                val radius = CornerRadius(20.dp.toPx())
                drawRoundRect(Color.Black, hole.topLeft, hole.size, radius, blendMode = BlendMode.Clear)
                drawRoundRect(Color(0xFFF77F00), hole.topLeft, hole.size, radius, style = Stroke(3.dp.toPx()))
            }
        }

        val topSafe = WindowInsets.safeDrawing.getTop(density) + margin
        val bottomSafe = height - WindowInsets.safeDrawing.getBottom(density) - margin
        val gap = with(density) { 14.dp.toPx() }
        // La bulle va du côté opposé à l'élément éclairé
        val wanted = when {
            target == null -> (height - cardHeight) / 2f
            target.center.y < height / 2f -> target.bottom + gap
            else -> target.top - gap - cardHeight
        }
        val top = wanted.coerceAtMost(bottomSafe - cardHeight).coerceAtLeast(topSafe)

        KalynoCard(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset { IntOffset(0, top.roundToInt()) }
                .padding(horizontal = 16.dp)
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .onSizeChanged { cardHeight = it.height }
        ) {
            Column(
                Modifier.heightIn(max = cardMaxHeight).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${index + 1} sur ${steps.size}", color = KalynoMuted, fontSize = 12.sp)
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onFinish) { Text("Sauter", color = KalynoMuted, fontWeight = FontWeight.Bold) }
                }
                KalynoProgressBar(progress = (index + 1f) / steps.size, height = 6.dp)
                Text(step.title, color = KalynoText, fontSize = 19.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold)
                Text(step.body, color = KalynoText, fontSize = 14.sp, lineHeight = 20.sp)
                Text(step.tip, color = KalynoAmberDeep, fontSize = 13.sp, lineHeight = 18.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (index > 0) {
                        TextButton(onClick = { page = index - 1 }) {
                            Text("Retour", color = KalynoMuted, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    KalynoPrimaryButton(
                        label = if (last) "Commencer" else "Suivant",
                        onClick = { if (last) onFinish() else page = index + 1 },
                        modifier = Modifier.weight(1f),
                        height = 46.dp
                    )
                }
            }
        }
    }
}
