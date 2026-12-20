package inc.`fun`.joyride

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PersianAssistantCoreTest {
    @Test fun validatesModelIntentTargetAndOperationPairs() {
        assertFalse(
            PersianCommandUnderstanding.isCompatibleAction(
                PersianCommandUnderstanding.Result(
                    PersianCommandUnderstanding.Kind.ACTION,
                    PersianCommandUnderstanding.Target.VOLUME,
                    PersianCommandUnderstanding.Operation.INCREASE
                )
            )
        )
        assertFalse(
            PersianCommandUnderstanding.isCompatibleAction(
                PersianCommandUnderstanding.Result(
                    PersianCommandUnderstanding.Kind.ACTION,
                    PersianCommandUnderstanding.Target.CAMERA,
                    PersianCommandUnderstanding.Operation.DECREASE
                )
            )
        )
        assertFalse(
            PersianCommandUnderstanding.isCompatibleAction(
                PersianCommandUnderstanding.Result(
                    PersianCommandUnderstanding.Kind.ACTION,
                    null,
                    PersianCommandUnderstanding.Operation.OPEN
                )
            )
        )
    }

    @Test fun plansOnlyExplicitlySequencedSupportedPersianActions() {
        val plan = AssistantCommandPlanner.createPlan(
            "وای فای رو روشن کن و بعد بلوتوث رو روشن کن"
        )
        assertEquals(listOf("وای فای رو روشن کن", "بلوتوث رو روشن کن"), plan)

        val threeSteps = AssistantCommandPlanner.createPlan(
            "دوربین رو باز کن و سپس نقشه رو باز کن و بعد تقویم رو باز کن"
        )
        assertEquals(3, threeSteps?.size)
    }

    @Test fun rejectsUnsafeAmbiguousAndOverlongMultiStepPlans() {
        assertTrue(
            AssistantCommandPlanner.createPlan(
                "وای فای رو روشن کن و بعد بلوتوث رو خاموش نکن"
            ) == null
        )
        assertTrue(
            AssistantCommandPlanner.createPlan(
                "وای فای رو روشن کن و بعد کار نامشخصی انجام بده"
            ) == null
        )
        assertTrue(
            AssistantCommandPlanner.createPlan(
                "وای فای رو روشن کن و بعد بلوتوث رو روشن کن و سپس دوربین رو باز کن و بعد نقشه رو باز کن و سپس تقویم رو باز کن"
            ) == null
        )
        assertTrue(AssistantCommandPlanner.createPlan("وای فای رو روشن کن") == null)
    }
}
