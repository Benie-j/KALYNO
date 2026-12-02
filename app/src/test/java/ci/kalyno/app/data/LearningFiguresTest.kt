package ci.kalyno.app.data

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LearningFiguresTest {

    private fun rows(json: String) = JSONArray(json)

    @Test
    fun groupsByCapsuleAndSortsByDisplayOrder() {
        val result = parseFigureRows(
            rows(
                """[
                {"capsule_id":"c1","figure_id":"f2","bucket":"kalyno-documents","storage_path":"figures/d/p2.png","aspect_ratio":1.5,"description":"Courbe","display_order":2},
                {"capsule_id":"c1","figure_id":"f1","bucket":"kalyno-documents","storage_path":"figures/d/p1.png","aspect_ratio":0.75,"description":null,"display_order":1},
                {"capsule_id":"c2","figure_id":"f3","bucket":"kalyno-documents","storage_path":"figures/d/p3.png","aspect_ratio":null,"display_order":1}
                ]"""
            )
        )

        assertEquals(listOf("f1", "f2"), result.getValue("c1").map { it.id })
        assertEquals(listOf("f3"), result.getValue("c2").map { it.id })
        assertEquals("Courbe", result.getValue("c1")[1].description)
        assertNull(result.getValue("c1")[0].description)
        assertEquals(0.75f, result.getValue("c1")[0].aspectRatio)
        assertNull(result.getValue("c2")[0].aspectRatio)
    }

    @Test
    fun ignoresIncompleteRows() {
        val result = parseFigureRows(
            rows(
                """[
                {"capsule_id":"c1","figure_id":"f1","storage_path":""},
                {"capsule_id":"c1","storage_path":"figures/d/p1.png"},
                {"figure_id":"f1","storage_path":"figures/d/p1.png"}
                ]"""
            )
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun usesDefaultBucketWhenMissing() {
        val result = parseFigureRows(
            rows("""[{"capsule_id":"c1","figure_id":"f1","storage_path":"figures/d/p1.png","display_order":1}]""")
        )
        assertEquals("kalyno-documents", result.getValue("c1").single().bucket)
    }

    @Test
    fun attachesPlacementIdsPerCapsuleAndFigure() {
        val figures = parseFigureRows(
            rows(
                """[
                {"capsule_id":"c1","figure_id":"f1","storage_path":"figures/d/p1.png","display_order":1},
                {"capsule_id":"c1","figure_id":"f2","storage_path":"figures/d/p2.png","display_order":2},
                {"capsule_id":"c2","figure_id":"f1","storage_path":"figures/d/p1.png","display_order":1}
                ]"""
            )
        )
        val result = attachPlacementIds(
            figures,
            rows(
                """[
                {"capsule_id":"c1","placement_id":"pl-a","figure_id":"f1"},
                {"capsule_id":"c1","placement_id":"pl-b","figure_id":"f1"},
                {"capsule_id":"c2","placement_id":"pl-c","figure_id":"f1"},
                {"capsule_id":"c1","figure_id":"f2"},
                {"placement_id":"pl-x","figure_id":"f1"}
                ]"""
            )
        )

        assertEquals(setOf("pl-a", "pl-b"), result.getValue("c1")[0].placementIds)
        assertTrue(result.getValue("c1")[1].placementIds.isEmpty())
        assertEquals(setOf("pl-c"), result.getValue("c2")[0].placementIds)
    }

    @Test
    fun attachPlacementIdsWithoutRowsLeavesFiguresUntouched() {
        val figures = parseFigureRows(
            rows("""[{"capsule_id":"c1","figure_id":"f1","storage_path":"figures/d/p1.png","display_order":1}]""")
        )
        assertEquals(figures, attachPlacementIds(figures, rows("[]")))
    }
}
