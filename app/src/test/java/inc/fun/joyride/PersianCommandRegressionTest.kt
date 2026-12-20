package inc.`fun`.joyride

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Additional regression coverage for conversational Persian parsing.
 * These tests exercise pure Kotlin logic and do not require a device,
 * microphone, network connection, or installed language model.
 */
class PersianCommandRegressionTest {

    @Test
    fun repliesToSimplePersianGreetingsWithSalam() {
        assertEquals("سلام", PersianCommandLibrary.greetingResponse("سلام"))
        assertEquals("سلام", PersianCommandLibrary.greetingResponse("سلام!"))
        assertEquals("سلام", PersianCommandLibrary.greetingResponse("درود"))
        assertNull(PersianCommandLibrary.greetingResponse("سلام، وای فای رو روشن کن"))
    }

    @Test
    fun parsesSpokenContactChoicesWithoutAcceptingUnlistedChoices() {
        assertEquals(0, PersianCommandParameters.parseContactChoiceIndex("اولی"))
        assertEquals(1, PersianCommandParameters.parseContactChoiceIndex("گزینه دوم"))
        assertEquals(2, PersianCommandParameters.parseContactChoiceIndex("سومی"))
        assertEquals(3, PersianCommandParameters.parseContactChoiceIndex("شماره چهار"))
        assertEquals(4, PersianCommandParameters.parseContactChoiceIndex("پنجمی"))
        assertNull(PersianCommandParameters.parseContactChoiceIndex("ششم"))
    }

    @Test
    fun refusesToExtractSmsTextWithoutRecipientOrSendBoundary() {
        assertEquals(
            "سلام، حالت چطوره؟",
            PersianCommandParameters.extractMessageBody("متن سلام، حالت چطوره؟ برای علی بفرست")
        )
        assertNull(PersianCommandParameters.extractMessageBody("متن سلام، حالت چطوره؟"))
        assertNull(PersianCommandParameters.extractMessageBody("برای علی پیامک بفرست"))
        assertNull(PersianCommandParameters.extractMessageBody("متن پیام"))
    }

    @Test
    fun recognizesConversationControlsInColloquialPersian() {
        assertTrue(PersianCommandUnderstanding.isCancelFollowUp("بیخیالش شو"))
        assertTrue(PersianCommandUnderstanding.isCancelFollowUp("منصرف شدم"))
        assertFalse(PersianCommandUnderstanding.isCancelFollowUp("ادامه بده"))

        assertTrue(PersianCommandUnderstanding.isNextFollowUp("مرحله بعد"))
        assertTrue(PersianCommandUnderstanding.isNextFollowUp("برو بعدی"))
        assertFalse(PersianCommandUnderstanding.isNextFollowUp("لغو کن"))

        assertTrue(PersianCommandUnderstanding.isCorrection("نه، منظورم بلوتوث بود"))
        assertTrue(PersianCommandUnderstanding.isCorrection("اصلاح می کنم"))
        assertFalse(PersianCommandUnderstanding.isCorrection("بلوتوث رو روشن کن"))
    }

    @Test
    fun parsesConditionalCommandsIntoSeparateBranchesWithoutExecutingThem() {
        val parsed = PersianCommandUnderstanding.parseConditional(
            "اگر وای فای روشن بود آن وقت بلوتوث را روشن کن وگرنه بلوتوث را خاموش کن"
        )
        assertNotNull(parsed)
        assertEquals("وای فای روشن بود", parsed?.condition)
        assertEquals("بلوتوث را روشن کن", parsed?.whenTrue)
        assertEquals("بلوتوث را خاموش کن", parsed?.whenFalse)

        assertNull(PersianCommandUnderstanding.parseConditional("بلوتوث را روشن کن"))
        assertNull(PersianCommandUnderstanding.parseConditional("اگر وای فای روشن بود"))
    }

    @Test
    fun parsesSpokenPercentagesAndRejectsOutOfRangeValues() {
        assertEquals(50, PersianCommandParameters.parseVolumePercent("صدا را روی پنجاه درصد بگذار"))
        assertEquals(75, PersianCommandParameters.parseVolumePercent("ولوم ۷۵٪"))
        assertEquals(0, PersianCommandParameters.parseVolumePercent("صدا صفر درصد"))
        assertEquals(100, PersianCommandParameters.parseVolumePercent("صد درصد"))
        assertNull(PersianCommandParameters.parseVolumePercent("صد و یک درصد"))
        assertNull(PersianCommandParameters.parseVolumePercent("پنجاه"))
    }

    @Test
    fun resolvesAlarmTimesOnlyWhenTheDayPeriodIsConsistent() {
        assertEquals(7, PersianCommandParameters.resolveAlarmHour(7, "ساعت هفت صبح"))
        assertEquals(19, PersianCommandParameters.resolveAlarmHour(7, "ساعت هفت شب"))
        assertEquals(0, PersianCommandParameters.resolveAlarmHour(12, "دوازده شب"))
        assertNull(PersianCommandParameters.resolveAlarmHour(7, "ساعت هفت"))
        assertNull(PersianCommandParameters.resolveAlarmHour(7, "هفت صبح و شب"))
        assertNull(PersianCommandParameters.resolveAlarmHour(19, "نوزده صبح"))
    }

    @Test
    fun rejectsInvalidOrExcessiveTimerDurations() {
        assertEquals(150, PersianCommandParameters.parseTimerSeconds("دو دقیقه و سی ثانیه"))
        assertEquals(86400, PersianCommandParameters.parseTimerSeconds("بیست و چهار ساعت"))
        assertNull(PersianCommandParameters.parseTimerSeconds("صفر ثانیه"))
        assertNull(PersianCommandParameters.parseTimerSeconds("بیست و پنج ساعت"))
    }

    @Test
    fun modelFallbackIsLimitedToUnknownOrAmbiguousUtterances() {
        assertTrue(
            PersianCommandUnderstanding.shouldConsultLocalModel(
                PersianCommandUnderstanding.Kind.UNKNOWN
            )
        )
        assertTrue(
            PersianCommandUnderstanding.shouldConsultLocalModel(
                PersianCommandUnderstanding.Kind.AMBIGUOUS
            )
        )
        listOf(
            PersianCommandUnderstanding.Kind.ACTION,
            PersianCommandUnderstanding.Kind.QUESTION,
            PersianCommandUnderstanding.Kind.NEGATED,
            PersianCommandUnderstanding.Kind.SEARCH,
            PersianCommandUnderstanding.Kind.APP_LAUNCH
        ).forEach { kind ->
            assertFalse(
                "Unexpected model fallback for $kind",
                PersianCommandUnderstanding.shouldConsultLocalModel(kind)
            )
        }
    }
}
