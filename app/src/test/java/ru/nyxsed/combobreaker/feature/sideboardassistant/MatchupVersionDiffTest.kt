package ru.nyxsed.combobreaker.feature.sideboardassistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.core.model.SideboardAction
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.diff.DiffKind
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.diff.MatchupVersionDiffCalculator
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.GenerationInfo
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.KnowledgeMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupAiInfo
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupAiVersion
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupPlanEntrySnapshot
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupPlanSnapshot
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardAssistantMode

class MatchupVersionDiffTest {

    private fun info(assumptions: List<String> = emptyList(), warnings: List<String> = emptyList()) = MatchupAiInfo(
        matchupId = 1,
        generation = GenerationInfo(
            interaction = AIInteractionMode.MANUAL,
            generatedAtMillis = 1,
            promptVersion = 10,
            deckFingerprint = "f",
            mode = SideboardAssistantMode.DIRECT_MATCHUP,
            knowledgeMode = KnowledgeMode.MODEL_KNOWLEDGE,
        ),
        explanations = emptyList(),
        assumptions = assumptions,
        warnings = warnings,
        sources = emptyList(),
        sourceOrigin = ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SourceOrigin.NONE,
    )

    private fun version(
        id: Long,
        plan: MatchupPlanSnapshot?,
        assumptions: List<String> = emptyList(),
        warnings: List<String> = emptyList(),
    ) = MatchupAiVersion(id, 1, true, info(assumptions, warnings), plan)

    private fun entry(
        cardId: Long,
        name: String,
        action: SideboardAction,
        quantity: Int,
        order: PlayOrder = PlayOrder.ON_THE_PLAY,
    ) = MatchupPlanEntrySnapshot(cardId, name, action, quantity, order)

    @Test
    fun `card lines are compared by id, name, action and play order`() {
        val before = version(
            1,
            MatchupPlanSnapshot(
                entries = listOf(
                    entry(1, "Pyroblast", SideboardAction.IN, 2),
                    entry(2, "Lava Spike", SideboardAction.OUT, 2),
                    entry(3, "Hydroblast", SideboardAction.IN, 1, PlayOrder.ON_THE_DRAW),
                ),
            ),
        )
        val after = version(
            2,
            MatchupPlanSnapshot(
                entries = listOf(
                    entry(1, "Pyroblast", SideboardAction.IN, 3),
                    entry(4, "Smash to Smithereens", SideboardAction.IN, 1),
                    entry(3, "Hydroblast", SideboardAction.IN, 1, PlayOrder.ON_THE_DRAW),
                ),
            ),
        )

        val diff = MatchupVersionDiffCalculator.compare(before, after)

        assertEquals(
            listOf(
                "Pyroblast IN ON_THE_PLAY QUANTITY_CHANGED 2->3",
                "Smash to Smithereens IN ON_THE_PLAY ADDED 0->1",
                "Lava Spike OUT ON_THE_PLAY REMOVED 2->0",
            ),
            diff.cardChanges.map { "${it.cardName} ${it.action} ${it.playOrder} ${it.kind} ${it.before}->${it.after}" },
        )
        assertTrue(diff.hasChanges)
        assertTrue(diff.isPlanCompared)
    }

    @Test
    fun `the same card id with another name is removed and added`() {
        val before = version(1, MatchupPlanSnapshot(entries = listOf(entry(1, "Old Name", SideboardAction.IN, 2))))
        val after = version(2, MatchupPlanSnapshot(entries = listOf(entry(1, "New Name", SideboardAction.IN, 2))))

        val diff = MatchupVersionDiffCalculator.compare(before, after)

        assertEquals(setOf(DiffKind.ADDED, DiffKind.REMOVED), diff.cardChanges.map { it.kind }.toSet())
    }

    @Test
    fun `advice, assumptions and warnings are compared separately`() {
        val before = version(
            1,
            MatchupPlanSnapshot(notes = "Attack", notesOnTheDraw = "Block"),
            assumptions = listOf("Old idea", "Shared"),
            warnings = listOf("Watch out"),
        )
        val after = version(
            2,
            MatchupPlanSnapshot(notes = "Attack", notesOnTheDraw = "Hold up removal"),
            assumptions = listOf("New idea", "Shared"),
            warnings = listOf("Watch out", "New warning"),
        )

        val diff = MatchupVersionDiffCalculator.compare(before, after)

        assertEquals(listOf(PlayOrder.ON_THE_DRAW), diff.adviceChanges.map { it.playOrder })
        assertEquals("Hold up removal", diff.adviceChanges.single().after)
        assertEquals(listOf("New idea"), diff.assumptionsAdded)
        assertEquals(listOf("Old idea"), diff.assumptionsRemoved)
        assertEquals(emptyList<String>(), diff.warningsRemoved)
        assertEquals(listOf("New warning"), diff.warningsAdded)
    }

    @Test
    fun `identical generations have no changes`() {
        val plan = MatchupPlanSnapshot(entries = listOf(entry(1, "Pyroblast", SideboardAction.IN, 2)))
        val diff = MatchupVersionDiffCalculator.compare(version(1, plan), version(2, plan))

        assertFalse(diff.hasChanges)
        assertTrue(diff.isPlanCompared)
    }

    @Test
    fun `a missing plan snapshot is reported instead of comparing everything as added`() {
        val before = version(1, plan = null, assumptions = listOf("Same"))
        val after = version(2, MatchupPlanSnapshot(entries = listOf(entry(1, "Pyroblast", SideboardAction.IN, 2))))

        val diff = MatchupVersionDiffCalculator.compare(before, after)

        assertFalse(diff.isPlanCompared)
        assertEquals(emptyList<Any>(), diff.cardChanges)
        assertTrue(diff.hasChanges) // "Same" disappeared from assumptions
        assertEquals(listOf("Same"), diff.assumptionsRemoved)
    }
}
