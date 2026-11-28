package dev.bplog.app.domain

import dev.bplog.app.domain.model.BpCategory
import dev.bplog.app.domain.model.BpCategory.Grade1
import dev.bplog.app.domain.model.BpCategory.Grade2
import dev.bplog.app.domain.model.BpCategory.Grade3
import dev.bplog.app.domain.model.BpCategory.HighNormal
import dev.bplog.app.domain.model.BpCategory.IsolatedSystolic
import dev.bplog.app.domain.model.BpCategory.Normal
import dev.bplog.app.domain.model.BpCategory.Optimal
import org.junit.Test
import kotlin.test.assertEquals

/** ESH 2023 classification, spec FR-011 and research R7. */
class EshClassifierTest {

    private fun assertCategory(expected: BpCategory, systolic: Int, diastolic: Int) =
        assertEquals(expected, EshClassifier.classify(systolic, diastolic), "for $systolic/$diastolic")

    @Test
    fun optimal() {
        assertCategory(Optimal, 60, 30)
        assertCategory(Optimal, 119, 79)
    }

    @Test
    fun normalEdges() {
        assertCategory(Normal, 120, 79)
        assertCategory(Normal, 129, 79)
        assertCategory(Normal, 119, 80)
        assertCategory(Normal, 119, 84)
        assertCategory(Normal, 129, 84)
    }

    @Test
    fun highNormalEdges() {
        assertCategory(HighNormal, 130, 70)
        assertCategory(HighNormal, 139, 70)
        assertCategory(HighNormal, 110, 85)
        assertCategory(HighNormal, 110, 89)
        assertCategory(HighNormal, 139, 89)
    }

    @Test
    fun grade1Edges() {
        assertCategory(Grade1, 140, 90)
        assertCategory(Grade1, 159, 99)
        assertCategory(Grade1, 120, 90)
        assertCategory(Grade1, 135, 99)
    }

    @Test
    fun grade2Edges() {
        assertCategory(Grade2, 160, 100)
        assertCategory(Grade2, 179, 109)
        assertCategory(Grade2, 130, 100)
        assertCategory(Grade2, 150, 109)
    }

    @Test
    fun grade3Edges() {
        assertCategory(Grade3, 180, 110)
        assertCategory(Grade3, 260, 159)
        assertCategory(Grade3, 140, 110)
        assertCategory(Grade3, 179, 115)
    }

    @Test
    fun mixedBandsTakeTheHigherBand() {
        assertCategory(HighNormal, 115, 86)
        assertCategory(Grade1, 145, 92)
        assertCategory(Grade2, 145, 102)
        assertCategory(Grade3, 165, 112)
    }

    @Test
    fun isolatedSystolicGrades() {
        assertCategory(IsolatedSystolic(1), 140, 89)
        assertCategory(IsolatedSystolic(1), 159, 60)
        assertCategory(IsolatedSystolic(2), 160, 89)
        assertCategory(IsolatedSystolic(2), 179, 70)
        assertCategory(IsolatedSystolic(3), 180, 89)
        assertCategory(IsolatedSystolic(3), 260, 40)
    }

    @Test
    fun boundaryBetweenHighNormalIshAndGrade1() {
        assertCategory(HighNormal, 139, 89)
        assertCategory(IsolatedSystolic(1), 140, 89)
        assertCategory(Grade1, 140, 90)
    }

    @Test
    fun stableKeysMatchCsvContract() {
        assertEquals("optimal", Optimal.key)
        assertEquals("normal", Normal.key)
        assertEquals("high_normal", HighNormal.key)
        assertEquals("grade_1", Grade1.key)
        assertEquals("grade_2", Grade2.key)
        assertEquals("grade_3", Grade3.key)
        assertEquals("isolated_systolic_grade_1", IsolatedSystolic(1).key)
        assertEquals("isolated_systolic_grade_3", IsolatedSystolic(3).key)
    }
}
