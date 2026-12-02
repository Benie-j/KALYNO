package ci.kalyno.app.ui.explorer

import ci.kalyno.app.data.LearningFigure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FigureMarkersTest {

    private fun fig(id: String, vararg placements: String) =
        LearningFigure(id = id, bucket = "b", storagePath = "figures/$id.png", placementIds = placements.toSet())

    private fun BodyLayout.shape(): List<String> = pieces.map {
        when (it) {
            is BodyPiece.Paragraph -> "T:" + it.text
            is BodyPiece.Figure -> "F:" + it.figure.id
        }
    }

    @Test
    fun placesFigureWhereTheMarkerIs() {
        val layout = layoutBodyWithFigures(
            listOf("Avant.", "[[figure:f1]]", "Après."),
            listOf(fig("f1"))
        )
        assertEquals(listOf("T:Avant.", "F:f1", "T:Après."), layout.shape())
        assertTrue(layout.trailingFigures.isEmpty())
    }

    @Test
    fun splitsAMarkerInsideAParagraph() {
        val layout = layoutBodyWithFigures(listOf("Voir [[figure:f1]] ci-dessous."), listOf(fig("f1")))
        assertEquals(listOf("T:Voir", "F:f1", "T:ci-dessous."), layout.shape())
    }

    @Test
    fun figuresWithoutMarkerStayAtTheEnd() {
        val layout = layoutBodyWithFigures(listOf("Texte [[figure:f2]]"), listOf(fig("f1"), fig("f2")))
        assertEquals(listOf("T:Texte", "F:f2"), layout.shape())
        assertEquals(listOf("f1"), layout.trailingFigures.map { it.id })
    }

    @Test
    fun unknownMarkerIsDroppedAndNeverShownAsText() {
        val layout = layoutBodyWithFigures(listOf("A [[figure:inconnue]] B"), listOf(fig("f1")))
        assertEquals(listOf("T:A", "T:B"), layout.shape())
        assertEquals(listOf("f1"), layout.trailingFigures.map { it.id })
    }

    @Test
    fun duplicateMarkerShowsTheFigureOnce() {
        val layout = layoutBodyWithFigures(listOf("[[figure:f1]]", "[[figure:f1]]"), listOf(fig("f1")))
        assertEquals(listOf("F:f1"), layout.shape())
        assertTrue(layout.trailingFigures.isEmpty())
    }

    @Test
    fun markerMatchingIsCaseAndSpaceTolerant() {
        val id = "176CF246-2793-40D3-8B98-7AE95EEBE282"
        val layout = layoutBodyWithFigures(
            listOf("[[ Figure : ${id.lowercase()} ]]"),
            listOf(fig(id))
        )
        assertEquals(listOf("F:$id"), layout.shape())
    }

    @Test
    fun htmlParagraphAroundALoneMarkerLeavesNoEmptyText() {
        val layout = layoutBodyWithFigures(listOf("<p>[[figure:f1]]</p>"), listOf(fig("f1")))
        assertEquals(listOf("F:f1"), layout.shape())
    }

    @Test
    fun noMarkerKeepsTheOldBehavior() {
        val layout = layoutBodyWithFigures(listOf("Un.", "Deux."), listOf(fig("f1"), fig("f2")))
        assertEquals(listOf("T:Un.", "T:Deux."), layout.shape())
        assertEquals(listOf("f1", "f2"), layout.trailingFigures.map { it.id })
    }

    @Test
    fun placesFigureByPlacementIdWrittenByTheSystem() {
        val layout = layoutBodyWithFigures(
            listOf("Avant.", "<p>[[figure:P-1]]</p>", "Après."),
            listOf(fig("f1", "p-1"))
        )
        assertEquals(listOf("T:Avant.", "F:f1", "T:Après."), layout.shape())
        assertTrue(layout.trailingFigures.isEmpty())
    }

    @Test
    fun figureAndItsPlacementShowOnlyOnce() {
        val layout = layoutBodyWithFigures(
            listOf("[[figure:p1]]", "[[figure:f1]]", "[[figure:p2]]"),
            listOf(fig("f1", "p1", "p2"))
        )
        assertEquals(listOf("F:f1"), layout.shape())
        assertTrue(layout.trailingFigures.isEmpty())
    }

    @Test
    fun placementOfAnotherFigureDoesNotHideUnreferencedFigures() {
        val layout = layoutBodyWithFigures(
            listOf("Texte.", "[[figure:p2]]"),
            listOf(fig("f1", "p1"), fig("f2", "p2"))
        )
        assertEquals(listOf("T:Texte.", "F:f2"), layout.shape())
        assertEquals(listOf("f1"), layout.trailingFigures.map { it.id })
    }
}
