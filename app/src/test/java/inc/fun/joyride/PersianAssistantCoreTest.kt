package inc.`fun`.joyride

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PersianAssistantCoreTest {
    @Test fun normalizesArabicLettersAndDigits() {
        assertEquals("کیفیت 123", PersianTextNormalizer.normalize("كیفيت ۱۲۳"))
    }

    @Test fun detectsExplicitNegation() {
        assertTrue(PersianIntentEngine.isExplicitlyNegated("وای فای را خاموش نکن"))
        assertFalse(PersianIntentEngine.isExplicitlyNegated("وای فای را خاموش کن"))
    }

    @Test fun extractsSearchQueryFromBothWordOrders() {
        assertEquals("آب و هوا", PersianIntentEngine.extractSearchQuery("جستجو درباره آب و هوا"))
        assertEquals("آب و هوا", PersianIntentEngine.extractSearchQuery("درباره آب و هوا جستجو کن"))
    }

    @Test fun plansOnlySupportedMultiStepCommands() {
        assertEquals(
            listOf("باز کن دوربین", "بلوتوث را باز کن"),
            AssistantCommandPlanner.createPlan("باز کن دوربین و بعد بلوتوث را باز کن")
        )
        assertEquals(null, AssistantCommandPlanner.createPlan("وای فای را خاموش نکن و بعد بلوتوث"))
        assertEquals(null, AssistantCommandPlanner.createPlan("کار ناشناخته و بعد بلوتوث"))
    }

    @Test fun selectsRecognizedActionOverUnrelatedSpeechHypothesis() {
        assertEquals(
            "وای فای را خاموش کن",
            PersianTranscriptSelector.select(listOf("یه چیزی بگو", "وای فای را خاموش کن"))
        )
    }

    @Test fun asksForClarificationWhenSpeechHypothesesConflict() {
        assertEquals(
            null,
            PersianTranscriptSelector.select(listOf("وای فای را خاموش کن", "بلوتوث را روشن کن"))
        )
    }

    @Test fun keepsFirstHypothesisForGeneralConversation() {
        assertEquals(
            "امروز چه خبر است؟",
            PersianTranscriptSelector.select(listOf("امروز چه خبر است؟", "امروز چخبره؟"))
        )
    }

    @Test fun recognizesAppLaunchRequests() {
        assertTrue(PersianIntentEngine.isAppLaunchRequest("باز کن دوربین"))
        assertTrue(PersianIntentEngine.isAppLaunchRequest("دوربین را اجرا کن"))
        assertFalse(PersianIntentEngine.isAppLaunchRequest("دوربین"))
    }
}
