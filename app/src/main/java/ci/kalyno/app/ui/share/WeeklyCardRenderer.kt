package ci.kalyno.app.ui.share

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import ci.kalyno.app.data.srs.WeeklyReport

/** Ce qu'il faut pour dessiner le bilan : le prénom, la série et le score de préparation sont facultatifs. */
data class WeeklyCardData(
    val nickname: String,
    val report: WeeklyReport,
    val streak: Int,
    val readinessPercent: Int?
)

/**
 * Carte « Ma semaine sur KALYNO » (9:16, idéale pour un statut WhatsApp ou à envoyer aux parents).
 * Dessinée au Canvas comme [QuoteCardRenderer] : rendu identique sur tous les téléphones.
 * À appeler hors du thread principal.
 */
object WeeklyCardRenderer {

    private const val W = 1080
    private const val H = 1920
    private const val MARGIN = 110f

    private val INK = Color.parseColor("#14213D")
    private val INK_DEEP = Color.parseColor("#0A1224")
    private val SUN = Color.parseColor("#F77F00")
    private val SUN_SOFT = Color.parseColor("#FFB45A")

    /** Légende envoyée avec l'image. */
    fun caption(data: WeeklyCardData): String {
        val r = data.report
        val who = data.nickname.trim().takeIf { it.isNotEmpty() }?.let { "$it a" } ?: "J'ai"
        return buildString {
            append("$who étudié ${r.daysStudied} ${if (r.daysStudied > 1) "jours" else "jour"} cette semaine sur KALYNO : ")
            append("${r.reviews} ${if (r.reviews > 1) "cartes révisées" else "carte révisée"}, ${r.successPercent} % de réussite.")
            data.readinessPercent?.let { append(" Prêt à $it % pour l'examen.") }
            append("\nRévise autrement.")
        }
    }

    fun render(data: WeeklyCardData): Bitmap {
        val bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val w = W.toFloat()
        val h = H.toFloat()
        val r = data.report

        canvas.drawRect(
            0f, 0f, w, h,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(0f, 0f, w * 0.55f, h, INK, INK_DEEP, Shader.TileMode.CLAMP) }
        )
        val soft = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(22, 255, 255, 255) }
        canvas.drawCircle(w * 0.95f, h * 0.07f, 400f, soft)
        canvas.drawCircle(w * 0.02f, h * 0.94f, 470f, soft)

        // En-tête
        canvas.drawCircle(MARGIN + 14f, 150f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SUN })
        canvas.drawText("KALYNO", MARGIN + 52f, 170f, text(Color.WHITE, 60f, bold = true).apply { letterSpacing = 0.2f })

        // Titre
        canvas.drawText("Ma semaine", MARGIN, 400f, text(Color.WHITE, 112f, bold = true))
        data.nickname.trim().takeIf { it.isNotEmpty() }?.let {
            canvas.drawText(ellipsize(it, 46f, w - 2 * MARGIN), MARGIN, 470f, text(SUN_SOFT, 46f, bold = true))
        }

        // Sept jours : plein = étudié
        val dotRadius = 46f
        val step = (w - 2 * MARGIN - 2 * dotRadius) / 6f
        val filled = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SUN }
        val empty = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(110, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = 5f
        }
        val initial = text(Color.argb(205, 255, 255, 255), 34f, bold = true).apply { textAlign = Paint.Align.CENTER }
        for (i in 0 until 7) {
            val cx = MARGIN + dotRadius + step * i
            canvas.drawCircle(cx, 640f, dotRadius, if (r.days[i]) filled else empty)
            canvas.drawText(r.dayInitials[i], cx, 740f, initial)
        }

        // Trois chiffres clés
        stat(canvas, 900f, "${r.daysStudied}/7", "jours étudiés")
        stat(canvas, 1130f, "${r.reviews}", if (r.reviews > 1) "cartes révisées" else "carte révisée")
        stat(canvas, 1360f, "${r.successPercent} %", "de réussite")

        // Préparation à l'examen et série
        val extra = buildList {
            data.readinessPercent?.let { add("Prêt à $it % pour l'examen") }
            if (data.streak > 1) add("Série de ${data.streak} jours")
        }
        if (extra.isNotEmpty()) {
            canvas.drawText(extra.joinToString("  ·  "), MARGIN, 1470f, text(SUN_SOFT, 42f, bold = true))
        }

        // Pied de carte
        canvas.drawLine(
            MARGIN, 1520f, w - MARGIN, 1520f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(60, 255, 255, 255); strokeWidth = 2f }
        )
        canvas.drawText("KALYNO", MARGIN, 1630f, text(Color.WHITE, 46f, bold = true).apply { letterSpacing = 0.16f })
        canvas.drawText("Révise autrement.", MARGIN, 1692f, text(Color.argb(205, 255, 255, 255), 38f, bold = false))

        val pill = text(SUN_SOFT, 34f, bold = true)
        val label = "Bilan de la semaine"
        val pillWidth = pill.measureText(label) + 72f
        val rect = RectF(w - MARGIN - pillWidth, 1590f, w - MARGIN, 1674f)
        canvas.drawRoundRect(
            rect, 42f, 42f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SUN; style = Paint.Style.STROKE; strokeWidth = 3f }
        )
        canvas.drawText(label, rect.left + 36f, rect.top + 54f, pill)
        return bitmap
    }

    private fun stat(canvas: Canvas, baseline: Float, number: String, label: String) {
        canvas.drawText(number, MARGIN, baseline, text(Color.WHITE, 150f, bold = true))
        canvas.drawText(label, MARGIN, baseline + 62f, text(SUN_SOFT, 46f, bold = true))
    }

    private fun text(color: Int, size: Float, bold: Boolean) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        textSize = size
        typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    /** Raccourcit un texte trop long (prénom) pour qu'il tienne dans [maxWidth] pixels. */
    private fun ellipsize(value: String, size: Float, maxWidth: Float): String {
        val paint = text(Color.WHITE, size, bold = true)
        if (paint.measureText(value) <= maxWidth) return value
        var out = value
        while (out.length > 1 && paint.measureText("$out…") > maxWidth) out = out.dropLast(1)
        return "$out…"
    }
}
