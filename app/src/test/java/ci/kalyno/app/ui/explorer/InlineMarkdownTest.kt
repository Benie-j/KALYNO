package ci.kalyno.app.ui.explorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fige la conversion du gras/italique Markdown en HTML simple lu par RichText. */
class InlineMarkdownTest {

    @Test fun grasEtItalique() {
        assertEquals("Le <strong>théorème</strong> est utile", markdownToHtml("Le **théorème** est utile"))
        assertEquals("Un mot <em>penché</em> ici", markdownToHtml("Un mot *penché* ici"))
        assertEquals("<strong><em>fort et penché</em></strong>", markdownToHtml("***fort et penché***"))
        assertEquals("<strong>gras</strong> et <em>italique</em>", markdownToHtml("__gras__ et _italique_"))
    }

    @Test fun italiqueDansUnGras() {
        assertEquals(
            "<strong>gras avec <em>italique</em> dedans</strong>",
            markdownToHtml("**gras avec *italique* dedans**")
        )
    }

    @Test fun plusieursGrasSurLaMemeLigne() {
        assertEquals("<strong>a</strong> et <strong>b</strong>", markdownToHtml("**a** et **b**"))
    }

    @Test fun multiplicationsEtSnakeCaseRestentIntacts() {
        assertEquals("3 * 4 * 5 = 60", markdownToHtml("3 * 4 * 5 = 60"))
        assertEquals("3*4*5 = 60", markdownToHtml("3*4*5 = 60"))
        assertEquals("une_variable_snake_case", markdownToHtml("une_variable_snake_case"))
    }

    @Test fun formulesEtBalisesNeSontJamaisTouchees() {
        assertEquals(
            "Soit \$x_1 * y_2\$ alors <strong>vrai</strong>",
            markdownToHtml("Soit \$x_1 * y_2\$ alors **vrai**")
        )
        assertEquals(
            "<strong>la formule \$a*b*c\$ est exacte</strong>",
            markdownToHtml("**la formule \$a*b*c\$ est exacte**")
        )
        assertEquals(
            "<span style=\"color:#fff*x*\"><strong>ok</strong></span>",
            markdownToHtml("<span style=\"color:#fff*x*\">**ok**</span>")
        )
    }

    @Test fun marqueurEchappeAfficheLeCaractere() {
        assertEquals(
            "<em>italique</em> puis *littéral* et <strong>gras</strong>",
            markdownToHtml("*italique* puis \\*littéral\\* et **gras**")
        )
    }

    @Test fun jamaisDeMarqueurSurPlusieursLignesOuNonFerme() {
        assertEquals("**gras\nsur deux lignes**", markdownToHtml("**gras\nsur deux lignes**"))
        assertEquals("**non fermé", markdownToHtml("**non fermé"))
    }

    @Test fun texteSansMarkdownInchange() {
        assertEquals("Aucun marqueur ici", markdownToHtml("Aucun marqueur ici"))
        assertFalse(hasInlineMarkdown("Aucun marqueur ici"))
        assertTrue(hasInlineMarkdown("**oui**"))
    }

    @Test fun texteBrutGardeSesRetoursALaLigne() {
        assertEquals("<strong>a</strong><br>b", withMarkdown("**a**\nb"))
        assertEquals("<p><strong>a</strong></p>\n", withMarkdown("<p>**a**</p>\n"))
    }

    @Test fun souligne() {
        assertEquals("Le <u>point d'ancrage</u> compte", markdownToHtml("Le ++point d'ancrage++ compte"))
        assertTrue(hasInlineMarkdown("++oui++"))
    }

    @Test fun souligneCombineAvecGrasEtItalique() {
        assertEquals("<strong><u>a</u></strong>", markdownToHtml("**++a++**"))
        assertEquals("<u><em>b</em></u>", markdownToHtml("++*b*++"))
    }

    @Test fun cPlusPlusEtAdditionsRestentIntacts() {
        assertEquals("On écrit en C++ puis en C++ aussi", markdownToHtml("On écrit en C++ puis en C++ aussi"))
        assertEquals("i++ et j++", markdownToHtml("i++ et j++"))
        assertEquals("a ++ b ++ c", markdownToHtml("a ++ b ++ c"))
    }

    @Test fun souligneEchappeEtFormulesProtegees() {
        assertEquals("<strong>x</strong> ++pas souligné++", markdownToHtml("**x** \\++pas souligné\\++"))
        assertEquals("\$a++b++c\$", markdownToHtml("\$a++b++c\$"))
    }

    @Test fun balisesUExistantesNeBougentPas() {
        assertEquals("<u>déjà souligné</u> et <strong>gras</strong>", markdownToHtml("<u>déjà souligné</u> et **gras**"))
    }
}
