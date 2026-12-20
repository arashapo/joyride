package inc.`fun`.joyride

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PersianAssistantCoreTest {

    @Test fun recognizesFollowUpRequestToSendPreviouslyReadScreenText() {
        listOf(
            "همین متن رو برای علی پیامک کن",
            "متنی که خوندی رو برای مریم بفرست",
            "همون متن رو برای رضا ارسال کن",
            "متنی که در مرورگر خواندی را کپی کن و برای مخاطب علی بفرست"
        ).forEach { assertTrue(it, PersianCommandUnderstanding.isSendLastReadTextRequest(it)) }
        assertFalse(PersianCommandUnderstanding.isSendLastReadTextRequest("برای علی یک پیام جدید بنویس"))
    }

    @Test fun recognizesNaturalCurrentScreenReadCommands() {
        listOf(
            "صفحه فعلی رو بخون",
            "صفحه ای که الان توش هستم رو بخون",
            "صفحه مرورگر رو بخون",
            "صفحه چت رو بخون",
            "این صفحه را بخوان",
            "صفحه فیلی بخون"
        ).forEach { assertTrue("Expected screen-read request: $it", PersianCommandUnderstanding.isReadScreenRequest(it)) }
        assertFalse(PersianCommandUnderstanding.isReadScreenRequest("صفحه مرورگر رو باز کن"))
        assertFalse(PersianCommandUnderstanding.isReadScreenRequest("متن صفحه را پاک کن"))
    }

    @Test fun understandsColloquialWifiCommands() {
        val result = PersianCommandUnderstanding.understand("نت رو قطع کن")
        assertEquals(PersianCommandUnderstanding.Kind.AMBIGUOUS, result.kind)
    }

    @Test fun understandsNaturalInternetAndWifiPhrasing() {
        val result = PersianCommandUnderstanding.understand("میشه اینترنت رو قطع کنی؟")
        assertEquals(PersianCommandUnderstanding.Kind.AMBIGUOUS, result.kind)
        assertEquals("منظورتان وای فای است یا اینترنت سیم کارت؟", result.clarification)
    }

    @Test fun understandsPoliteEnableAndDisableRequests() {
        assertEquals(
            PersianCommandUnderstanding.Operation.ENABLE,
            PersianCommandUnderstanding.understand("لطفاً بلوتوث رو روشن کنی").operation
        )
        assertEquals(
            PersianCommandUnderstanding.Operation.DISABLE,
            PersianCommandUnderstanding.understand("لطفاً وای فای رو خاموش کنی").operation
        )
    }

    @Test fun understandsWifiSynonymsAndInformalSpeech() {
        val first = PersianCommandUnderstanding.understand("وایفای رو خاموشش کن")
        val second = PersianCommandUnderstanding.understand("اینترنت بی سیم رو وصل کن")
        assertEquals(PersianCommandUnderstanding.Target.WIFI, first.target)
        assertEquals(PersianCommandUnderstanding.Operation.DISABLE, first.operation)
        assertEquals(PersianCommandUnderstanding.Target.WIFI, second.target)
        assertEquals(PersianCommandUnderstanding.Operation.ENABLE, second.operation)
    }

    @Test fun understandsVolumeAndBrightnessOperations() {
        assertEquals(
            PersianCommandUnderstanding.Operation.INCREASE,
            PersianCommandUnderstanding.understand("ولوم رو ببر بالا").operation
        )
        assertEquals(
            PersianCommandUnderstanding.Target.BRIGHTNESS,
            PersianCommandUnderstanding.understand("نور صفحه رو کم کن").target
        )
    }

    @Test fun separatesQuestionsFromDeviceActions() {
        assertEquals(
            PersianCommandUnderstanding.Kind.QUESTION,
            PersianCommandUnderstanding.understand("بلوتوث چیه؟").kind
        )
        assertEquals(
            PersianCommandUnderstanding.Kind.ACTION,
            PersianCommandUnderstanding.understand("بلوتوث رو روشن کن").kind
        )
    }

    @Test fun refusesAmbiguousMultiTargetCommands() {
        assertEquals(
            PersianCommandUnderstanding.Kind.AMBIGUOUS,
            PersianCommandUnderstanding.understand("وای فای و بلوتوث رو روشن کن").kind
        )
    }

    @Test fun doesNotExecuteNegatedCommands() {
        assertEquals(
            PersianCommandUnderstanding.Kind.NEGATED,
            PersianCommandUnderstanding.understand("وای فای رو خاموش نکن").kind
        )
    }


    @Test fun distinguishesConversationalQuestionsFromPoliteCommands() {
        assertEquals(
            PersianCommandUnderstanding.Kind.QUESTION,
            PersianCommandUnderstanding.understand("اینترنت چجوری کار می کنه؟").kind
        )
        assertEquals(
            PersianCommandUnderstanding.Kind.AMBIGUOUS,
            PersianCommandUnderstanding.understand("میشه اینترنت رو قطع کنی؟").kind
        )
    }

    @Test fun validatesModelIntentTargetAndOperationPairs() {
        assertTrue(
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


    @Test fun recognizesExpandedPhoneAndOrganizerTargets() {
        assertEquals(
            PersianCommandUnderstanding.Target.PHONE,
            PersianCommandUnderstanding.understand("شماره گیر رو باز کن").target
        )
        assertEquals(
            PersianCommandUnderstanding.Target.CALENDAR,
            PersianCommandUnderstanding.understand("تقویم رو باز کن").target
        )
        assertEquals(
            PersianCommandUnderstanding.Target.TIMER,
            PersianCommandUnderstanding.understand("تایمر پنج دقیقه").target
        )
        assertEquals(
            PersianCommandUnderstanding.Target.FILES,
            PersianCommandUnderstanding.understand("مدیریت فایل رو باز کن").target
        )
    }


    @Test fun understandsExplicitAlarmSchedulingRequest() {
        val result = PersianCommandUnderstanding.understand("آلارم ساعت ۷:۳۰ صبح بذار")
        assertEquals(PersianCommandUnderstanding.Kind.ACTION, result.kind)
        assertEquals(PersianCommandUnderstanding.Target.ALARM, result.target)
        assertEquals(PersianCommandUnderstanding.Operation.SET, result.operation)
        assertTrue(PersianCommandUnderstanding.isCompatibleAction(result))
    }

    @Test fun acceptsOnlyOpenOperationForMessagingAndFiles() {
        assertTrue(
            PersianCommandUnderstanding.isCompatibleAction(
                PersianCommandUnderstanding.Result(
                    PersianCommandUnderstanding.Kind.ACTION,
                    PersianCommandUnderstanding.Target.MESSAGES,
                    PersianCommandUnderstanding.Operation.OPEN
                )
            )
        )
        assertFalse(
            PersianCommandUnderstanding.isCompatibleAction(
                PersianCommandUnderstanding.Result(
                    PersianCommandUnderstanding.Kind.ACTION,
                    PersianCommandUnderstanding.Target.FILES,
                    PersianCommandUnderstanding.Operation.DISABLE
                )
            )
        )
    }

    @Test fun normalizesArabicLettersAndDigits() {
        assertEquals("کیفیت 123", PersianTextNormalizer.normalize("كیفيت ۱۲۳"))
    }

    @Test fun detectsExplicitNegation() {
        assertTrue(PersianIntentEngine.isExplicitlyNegated("وای فای را خاموش نکن"))
        assertFalse(PersianIntentEngine.isExplicitlyNegated("وای فای را خاموش کن"))
    }

    @Test fun recognizesInformationRequestsWithoutOpeningDeviceSettings() {
        assertTrue(PersianIntentEngine.isInformationRequest("بلوتوث چیست؟"))
        assertTrue(PersianIntentEngine.isInformationRequest("تفاوت وای فای و بلوتوث را توضیح بده"))
        assertFalse(PersianIntentEngine.isInformationRequest("بلوتوث را روشن کن"))
    }

    @Test fun detectsMultipleDeviceTargetsBeforeExecutingOne() {
        assertTrue(PersianIntentEngine.hasMultipleActionTargets("وای فای و بلوتوث را روشن کن"))
        assertFalse(PersianIntentEngine.hasMultipleActionTargets("وای فای را روشن کن"))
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
        assertEquals(
            listOf("باز کن دوربین", "تقویم رو باز کن"),
            AssistantCommandPlanner.createPlan("باز کن دوربین و بعد تقویم رو باز کن")
        )
        assertEquals(
            listOf("باز کن دوربین", "بلوتوث رو روشن کن", "تقویم رو باز کن"),
            AssistantCommandPlanner.createPlan("باز کن دوربین، سپس بلوتوث رو روشن کن و بعدش تقویم رو باز کن")
        )
        assertEquals(
            listOf("باز کن دوربین", "تقویم رو باز کن"),
            AssistantCommandPlanner.createPlan("باز کن دوربین بعد از اون تقویم رو باز کن")
        )
        assertEquals(
            listOf("دوربین رو باز کن", "بلوتوث رو روشن کن"),
            AssistantCommandPlanner.createPlan("اول دوربین رو باز کن، بعدش بلوتوث رو روشن کن")
        )
        assertEquals(
            listOf("تقویم رو باز کن", "تنظیمات رو باز کن"),
            AssistantCommandPlanner.createPlan("در ابتدا تقویم رو باز کن؛ سپس تنظیمات رو باز کن")
        )
        assertEquals(null, AssistantCommandPlanner.createPlan("دوربین و بلوتوث را روشن کن"))
        assertEquals(null, AssistantCommandPlanner.createPlan("بلوتوث بعدش دوربین"))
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

    @Test fun installedAppMatcherPrefersExactLabel() {
        assertEquals(
            InstalledAppMatcher.Result.Found("pkg.chat"),
            InstalledAppMatcher.resolve("chat", listOf("pkg.chat" to "Chat", "pkg.chat.business" to "Chat Business"))
        )
    }

    @Test fun installedAppMatcherRejectsAmbiguousPrefixes() {
        assertEquals(
            InstalledAppMatcher.Result.Ambiguous,
            InstalledAppMatcher.resolve("chat", listOf("pkg.one" to "Chat One", "pkg.two" to "Chat Two"))
        )
    }

    @Test fun installedAppMatcherDoesNotUseUnsafeSubstringMatches() {
        assertEquals(
            InstalledAppMatcher.Result.NotFound,
            InstalledAppMatcher.resolve("gram", listOf("pkg.telegram" to "Telegram"))
        )
    }

    @Test fun extractsPhoneNumbersFromPersianAndInternationalDigits() {
        assertEquals("09123456789", PersianIntentEngine.extractPhoneNumber("به ۰۹۱۲۳۴۵۶۷۸۹ زنگ بزن"))
        assertEquals("125", PersianIntentEngine.extractPhoneNumber("با شماره ۱۲۵ تماس بگیر"))
        assertEquals("+14165550123", PersianIntentEngine.extractPhoneNumber("با +1 416 555 0123 تماس بگیر"))
        assertEquals(null, PersianIntentEngine.extractPhoneNumber("به مادرم زنگ بزن"))
    }

    @Test fun onlyExtractsSmsTextAfterExplicitMarker() {
        assertEquals("سلام حالت چطوره", PersianIntentEngine.extractExplicitMessageBody("به 09123456789 پیام بده: سلام حالت چطوره"))
        assertEquals("", PersianIntentEngine.extractExplicitMessageBody("به 09123456789 پیام بده"))
        assertEquals(
            "سلام، حالت چطوره؟",
            PersianIntentEngine.extractExplicitMessageBody("به 09123456789 پیام بده با متن: سلام، حالت چطوره؟")
        )
        assertEquals(
            "متن ساده",
            PersianIntentEngine.extractExplicitMessageBody("به 09123456789 پیام بده: متن ساده")
        )
    }

    @Test fun recognizesColloquialCallAndMessageCommands() {
        assertEquals(
            PersianCommandUnderstanding.Target.PHONE,
            PersianCommandUnderstanding.understand("به مادرم زنگ بزن").target
        )
        assertEquals(
            PersianCommandUnderstanding.Target.MESSAGES,
            PersianCommandUnderstanding.understand("به دوستم پیام بده").target
        )
    }

    @Test fun recognizesAppLaunchRequests() {
        assertTrue(PersianIntentEngine.isAppLaunchRequest("باز کن دوربین"))
        assertTrue(PersianIntentEngine.isAppLaunchRequest("دوربین را اجرا کن"))
        assertTrue(PersianIntentEngine.isAppLaunchRequest("تلگرام رو بیار بالا"))
        assertTrue(PersianIntentEngine.isAppLaunchRequest("برو تو تلگرام"))
        assertFalse(PersianIntentEngine.isAppLaunchRequest("دوربین"))
    }

    @Test fun recognizesAdditionalColloquialWifiRequests() {
        val off = PersianCommandUnderstanding.understand("نت رو قطع کن")
        assertEquals(PersianCommandUnderstanding.Kind.AMBIGUOUS, off.kind)

        val on = PersianCommandUnderstanding.understand("اینترنت بی سیم رو وصل کن")
        assertEquals(PersianCommandUnderstanding.Target.WIFI, on.target)
        assertEquals(PersianCommandUnderstanding.Operation.ENABLE, on.operation)
    }

    @Test fun rejectsModelLikeActionsWithIncompatiblePhoneAndMessageOperations() {
        assertFalse(PersianCommandUnderstanding.isCompatibleAction(
            PersianCommandUnderstanding.Result(
                PersianCommandUnderstanding.Kind.ACTION,
                PersianCommandUnderstanding.Target.PHONE,
                PersianCommandUnderstanding.Operation.DISABLE
            )
        ))
        assertFalse(PersianCommandUnderstanding.isCompatibleAction(
            PersianCommandUnderstanding.Result(
                PersianCommandUnderstanding.Kind.ACTION,
                PersianCommandUnderstanding.Target.MESSAGES,
                PersianCommandUnderstanding.Operation.ENABLE
            )
        ))
    }

    @Test fun keepsPhoneAndSmsTargetsDistinctForColloquialRequests() {
        assertEquals(
            PersianCommandUnderstanding.Target.PHONE,
            PersianCommandUnderstanding.understand("به مادرم زنگ بزن").target
        )
        assertEquals(
            PersianCommandUnderstanding.Target.MESSAGES,
            PersianCommandUnderstanding.understand("به مادرم پیام بده").target
        )
    }


    @Test fun understandsAttachedPersianObjectMarkersAndSpokenForms() {
        val cases = listOf(
            "بلوتوثو روشن کن" to (PersianCommandUnderstanding.Target.BLUETOOTH to PersianCommandUnderstanding.Operation.ENABLE),
            "وایفای رو روشنش کن" to (PersianCommandUnderstanding.Target.WIFI to PersianCommandUnderstanding.Operation.ENABLE),
            "میشه بلوتوث رو فعالش کنی" to (PersianCommandUnderstanding.Target.BLUETOOTH to PersianCommandUnderstanding.Operation.ENABLE),
            "لطفا وایفای رو خاموشش کن" to (PersianCommandUnderstanding.Target.WIFI to PersianCommandUnderstanding.Operation.DISABLE)
        )
        assertEquals(
            PersianCommandUnderstanding.Kind.AMBIGUOUS,
            PersianCommandUnderstanding.understand("نتو قطع کن").kind
        )
        cases.forEach { (phrase, expected) ->
            val actual = PersianCommandUnderstanding.understand(phrase)
            assertEquals(phrase, expected.first, actual.target)
            assertEquals(phrase, expected.second, actual.operation)
            assertTrue(phrase, PersianCommandUnderstanding.isCompatibleAction(actual))
        }
    }

    @Test fun keepsQuestionsAndNegationAheadOfExpandedColloquialAliases() {
        assertEquals(
            PersianCommandUnderstanding.Kind.QUESTION,
            PersianCommandUnderstanding.understand("بلوتوث چجوری کار می کنه؟").kind
        )
        assertEquals(
            PersianCommandUnderstanding.Kind.NEGATED,
            PersianCommandUnderstanding.understand("نمیخوام وایفای روشن بشه").kind
        )
        assertEquals(
            PersianCommandUnderstanding.Kind.AMBIGUOUS,
            PersianCommandUnderstanding.understand("بلوتوث و وای فای رو روشن کن").kind
        )
    }

    @Test fun recognizesEverydayVolumeAndLocationPhrases() {
        assertEquals(
            PersianCommandUnderstanding.Target.VOLUME,
            PersianCommandUnderstanding.understand("صدای گوشی رو بیشتر کن").target
        )
        assertEquals(
            PersianCommandUnderstanding.Operation.DECREASE,
            PersianCommandUnderstanding.understand("ولومو آروم کن").operation
        )
        assertEquals(
            PersianCommandUnderstanding.Target.LOCATION,
            PersianCommandUnderstanding.understand("جی پی اس رو باز کن").target
        )
    }


    @Test fun normalizesArabicDiacriticsAndColloquialContractions() {
        assertEquals("سلام علیکم", PersianTextNormalizer.normalize("سَلام عَلَيْكُم"))
        assertEquals("می خواهم اینترنت را قطع کنم", PersianIntentEngine.canonicalize("می‌خوام اینترنت رو قطع کنم"))
        assertEquals("بلوتوث را روشن کن", PersianIntentEngine.canonicalize("بلوتوثو روشن کن"))
    }

    @Test fun understandsMoreColloquialVerbAndObjectForms() {
        val active = PersianCommandUnderstanding.understand("میشه بلوتوث رو فعالش کنی")
        assertEquals(PersianCommandUnderstanding.Kind.ACTION, active.kind)
        assertEquals(PersianCommandUnderstanding.Target.BLUETOOTH, active.target)
        assertEquals(PersianCommandUnderstanding.Operation.ENABLE, active.operation)

        val volume = PersianCommandUnderstanding.understand("صداشو کم کن")
        assertEquals(PersianCommandUnderstanding.Target.VOLUME, volume.target)
        assertEquals(PersianCommandUnderstanding.Operation.DECREASE, volume.operation)
    }

    @Test fun prioritizesQuestionsOverNegativeQuestionWording() {
        assertEquals(
            PersianCommandUnderstanding.Kind.QUESTION,
            PersianCommandUnderstanding.understand("چرا وای فای رو خاموش نکنم؟").kind
        )
        assertEquals(
            PersianCommandUnderstanding.Kind.NEGATED,
            PersianCommandUnderstanding.understand("نمی خوام وای فای روشن بشه").kind
        )
    }

    @Test fun speechSelectorRejectsDifferentOperationsOnSameTarget() {
        assertEquals(
            null,
            PersianTranscriptSelector.select(listOf("بلوتوث رو روشن کن", "بلوتوث رو خاموش کن"))
        )
        assertEquals(
            "میشه بلوتوث رو فعالش کنی",
            PersianTranscriptSelector.select(listOf("یه چیزی بگو", "میشه بلوتوث رو فعالش کنی"))
        )
    }

    @Test fun speechSelectorRejectsConflictingNumericParameters() {
        assertEquals(
            null,
            PersianTranscriptSelector.select(listOf("صدا رو روی بیست درصد تنظیم کن", "صدا رو روی هشتاد درصد تنظیم کن"))
        )
        assertEquals(
            null,
            PersianTranscriptSelector.select(listOf("برای ساعت هفت صبح آلارم بذار", "برای ساعت نه صبح آلارم بذار"))
        )
        assertEquals(
            null,
            PersianTranscriptSelector.select(listOf("برای ساعت هفت آلارم بذار", "برای ساعت نه آلارم بذار"))
        )
        assertEquals(
            null,
            PersianTranscriptSelector.select(listOf("برای پنج دقیقه تایمر بذار", "برای ده دقیقه تایمر بذار"))
        )
    }


    @Test fun asksWhichInternetConnectionTheUserMeans() {
        val mobileData = PersianCommandUnderstanding.understand("دیتای گوشی رو خاموش کن")
        assertEquals(PersianCommandUnderstanding.Kind.ACTION, mobileData.kind)
        assertEquals(PersianCommandUnderstanding.Target.MOBILE_DATA, mobileData.target)
        assertEquals(PersianCommandUnderstanding.Operation.DISABLE, mobileData.operation)
        val wifi = PersianCommandUnderstanding.understand("اینترنت بی سیم رو وصل کن")
        assertEquals(PersianCommandUnderstanding.Kind.ACTION, wifi.kind)
        assertEquals(PersianCommandUnderstanding.Target.WIFI, wifi.target)
    }


    @Test fun understandsInCallSpeakerphoneCommandsInNaturalPersian() {
        val cases = listOf(
            "بلندگو رو فعال کن" to PersianCommandUnderstanding.Operation.ENABLE,
            "تماس رو بذار روی اسپیکر" to PersianCommandUnderstanding.Operation.ENABLE,
            "صدا رو از بلندگو پخش کن" to PersianCommandUnderstanding.Operation.ENABLE,
            "بلندگو رو خاموش کن" to PersianCommandUnderstanding.Operation.DISABLE
        )
        cases.forEach { (phrase, operation) ->
            val result = PersianCommandUnderstanding.understand(phrase)
            assertEquals(phrase, PersianCommandUnderstanding.Kind.ACTION, result.kind)
            assertEquals(phrase, PersianCommandUnderstanding.Target.SPEAKERPHONE, result.target)
            assertEquals(phrase, operation, result.operation)
            assertFalse(phrase, PersianCommandUnderstanding.isCompatibleAction(result))
        }
    }


    @Test fun exposesOfflinePersianCommandLibraryOnHelpRequests() {
        assertTrue(PersianCommandLibrary.isHelpRequest("چه دستورهایی بلدی؟"))
        assertTrue(PersianCommandLibrary.isHelpRequest("کمکم کن"))
        assertFalse(PersianCommandLibrary.isHelpRequest("بلوتوث رو روشن کن"))
        assertTrue(PersianCommandLibrary.helpText().contains("تماس و ارتباط"))
        assertTrue(PersianCommandLibrary.helpText().contains("اتصال و شبکه"))
        assertTrue(PersianCommandLibrary.categories().size >= 6)
        val help = PersianCommandLibrary.helpText()
        assertFalse(help.contains("یک آهنگ پخش کن"))
        assertFalse(help.contains("وایفای رو وصل کن"))
        assertFalse(help.contains("بلوتوثو خاموش کن"))
        assertFalse(help.contains("تماس رو روی بلندگو بذار"))
        assertTrue(help.contains("پخش مستقیم آهنگ هنوز پشتیبانی نمی‌شود"))
        assertTrue(help.contains("صفحه رسمی اندروید"))
        assertTrue(help.contains("نمیخوام وای فای خاموش بشه"))
        assertTrue(help.contains("بیست و پنج دقیقه"))
        assertTrue(help.contains("به‌جای حدس‌زدن"))
    }

    @Test fun parsesSpokenPersianAlarmTimes() {
        assertEquals(7 to 0, PersianCommandParameters.parseAlarmTime("برای ساعت هفت صبح آلارم بذار"))
        assertEquals(19 to 30, PersianCommandParameters.parseAlarmTime("آلارم ساعت ۱۹:۳۰ تنظیم کن"))
        assertEquals(7 to 30, PersianCommandParameters.parseAlarmTime("ساعت ۷:۳۰ صبح آلارم بذار"))
        assertEquals(23 to 0, PersianCommandParameters.parseAlarmTime("برای ساعت بیست و سه آلارم بذار"))
        assertEquals(21 to 15, PersianCommandParameters.parseAlarmTime("ساعت بیست و یک:۱۵"))
        assertEquals(null, PersianCommandParameters.parseAlarmTime("ساعت دویست و سی و پنج"))
        assertEquals(null, PersianCommandParameters.parseAlarmTime("آلارم ساعت ۲۵:۷۰"))
        assertEquals(null, PersianCommandParameters.parseAlarmTime("آلارم بذار"))
    }

    @Test fun parsesPersianTimerDurationsAndRejectsUnsafeValues() {
        assertEquals(300, PersianCommandParameters.parseTimerSeconds("تایمر ۵ دقیقه"))
        assertEquals(90, PersianCommandParameters.parseTimerSeconds("تایمر ۹۰ ثانیه"))
        assertEquals(1800, PersianCommandParameters.parseTimerSeconds("نیم ساعت تایمر"))
        assertEquals(5400, PersianCommandParameters.parseTimerSeconds("برای یک ساعت و نیم تایمر بذار"))
        assertEquals(5400, PersianCommandParameters.parseTimerSeconds("یک ساعت و نیم ساعت"))
        assertEquals(150, PersianCommandParameters.parseTimerSeconds("دو دقیقه و سی ثانیه"))
        assertEquals(330, PersianCommandParameters.parseTimerSeconds("پنج دقیقه و نیم"))
        assertEquals(9000, PersianCommandParameters.parseTimerSeconds("تایمر صد و پنجاه دقیقه"))
        assertEquals(14100, PersianCommandParameters.parseTimerSeconds("تایمر دویست و سی و پنج دقیقه"))
        assertTrue(PersianCommandParameters.parseTimerSeconds("تایمر") == null)
        assertTrue(PersianCommandParameters.parseTimerSeconds("تایمر ۲۵ ساعت") == null)
        assertTrue(PersianCommandParameters.parseTimerSeconds("تایمر صفر دقیقه") == null)
        assertTrue(PersianCommandParameters.parseTimerSeconds("تایمر 999999999999999999999999 ساعت") == null)
    }


    @Test fun ignoresPurposeClausesWhenChoosingTheCommandTarget() {
        val location = PersianCommandUnderstanding.understand(
            "لطفاً موقعیت مکانی گوشی رو برای استفاده از نقشه روشن کن"
        )
        assertEquals(PersianCommandUnderstanding.Kind.ACTION, location.kind)
        assertEquals(PersianCommandUnderstanding.Target.LOCATION, location.target)
        assertEquals(PersianCommandUnderstanding.Operation.ENABLE, location.operation)

        val wifi = PersianCommandUnderstanding.understand(
            "وای فای رو روشن کن تا اینترنت کار کنه"
        )
        assertEquals(PersianCommandUnderstanding.Target.WIFI, wifi.target)
        assertEquals(PersianCommandUnderstanding.Operation.ENABLE, wifi.operation)

        assertEquals(
            PersianCommandUnderstanding.Kind.AMBIGUOUS,
            PersianCommandUnderstanding.understand("وای فای و بلوتوث رو روشن کن").kind
        )
    }

    @Test fun recognizesEnteringSettingsAsAnOpenCommand() {
        val result = PersianCommandUnderstanding.understand("وارد تنظیمات گوشی شو")
        assertEquals(PersianCommandUnderstanding.Kind.ACTION, result.kind)
        assertEquals(PersianCommandUnderstanding.Target.SETTINGS, result.target)
        assertEquals(PersianCommandUnderstanding.Operation.OPEN, result.operation)
        assertTrue(PersianCommandUnderstanding.isCompatibleAction(result))

        val explained = PersianCommandUnderstanding.understand(
            "وارد تنظیمات گوشی شو تا گزینه‌ها رو بررسی کنم"
        )
        assertEquals(PersianCommandUnderstanding.Target.SETTINGS, explained.target)
        assertEquals(PersianCommandUnderstanding.Operation.OPEN, explained.operation)
    }

    @Test fun understandsAtLeastTwentyLongNaturalPersianCommands() {
        val longCommands = listOf(
            "لطفاً اگه امکانش هست وای فای گوشی من رو روشن کن",
            "می‌خوام بلوتوث دستگاه رو برای اتصال هدفون فعال کنی",
            "وقتی لازم نداری حالت پرواز رو خاموش کن",
            "لطفاً موقعیت مکانی گوشی رو برای استفاده از نقشه روشن کن",
            "اگه میشه هات اسپات رو فعال کن تا اینترنت رو به اشتراک بذارم",
            "نور صفحه نمایش رو یک مقدار بیشتر کن که بهتر ببینم",
            "صدای رسانه گوشی رو کمی کمتر کن چون الان زیاده",
            "لطفاً برنامه دوربین گوشی رو برام باز کن",
            "می‌خوام برنامه موسیقی رو باز کنی تا آهنگ گوش بدم",
            "برای پیدا کردن مسیر برنامه نقشه رو باز کن",
            "لطفاً برای ساعت هفت صبح آلارم بذار",
            "برنامه شماره گیر گوشی رو باز کن تا تماس بگیرم",
            "لطفاً پیامک رو باز کن تا پیام‌هام رو ببینم",
            "تقویم گوشی رو باز کن تا برنامه امروز رو بررسی کنم",
            "دفترچه مخاطبین رو برام باز کن",
            "لطفاً فایل های من رو باز کن تا پوشه‌ها رو ببینم",
            "برای اینکه بعداً یادم نره تایمر ده دقیقه‌ای تنظیم کن",
            "وارد تنظیمات گوشی شو تا گزینه‌ها رو بررسی کنم",
            "لطفاً بخش حریم خصوصی گوشی رو باز کن",
            "مدیریت برنامه رو برام باز کن تا برنامه‌های نصب‌شده رو ببینم"
        )
        assertEquals(20, longCommands.size)
        longCommands.forEachIndexed { index, sentence ->
            val result = PersianCommandUnderstanding.understand(sentence)
            assertEquals("جمله شماره ${index + 1}: $sentence", PersianCommandUnderstanding.Kind.ACTION, result.kind)
            assertTrue("جمله شماره ${index + 1}: $sentence / $result", PersianCommandUnderstanding.isCompatibleAction(result))
        }
    }

    @Test fun rejectsOperationsThatTheSelectedTargetCannotPerform() {
        val unsupportedCommands = listOf(
            "تنظیمات گوشی رو خاموش کن",
            "حریم خصوصی رو فعال کن",
            "زبان گوشی رو بیشتر کن",
            "وای فای رو بیشتر کن",
            "تایمر رو خاموش کن",
            "آلارم رو زیاد کن"
        )
        unsupportedCommands.forEach { command ->
            val result = PersianCommandUnderstanding.understand(command)
            assertEquals(command, PersianCommandUnderstanding.Kind.ACTION, result.kind)
            assertFalse("$command -> $result", PersianCommandUnderstanding.isCompatibleAction(result))
        }

        val supportedCommands = listOf(
            "وای فای رو روشن کن",
            "وارد تنظیمات گوشی شو",
            "برای ساعت هفت آلارم تنظیم کن",
            "تایمر پنج دقیقه تنظیم کن"
        )
        supportedCommands.forEach { command ->
            val result = PersianCommandUnderstanding.understand(command)
            assertEquals(command, PersianCommandUnderstanding.Kind.ACTION, result.kind)
            assertTrue("$command -> $result", PersianCommandUnderstanding.isCompatibleAction(result))
        }
    }

    @Test fun settingsFeedbackNeverClaimsProtectedTogglesWereChanged() {
        val cases = listOf(
            Triple(PersianCommandUnderstanding.Target.WIFI, PersianCommandUnderstanding.Operation.ENABLE, "وای فای"),
            Triple(PersianCommandUnderstanding.Target.BLUETOOTH, PersianCommandUnderstanding.Operation.DISABLE, "بلوتوث"),
            Triple(PersianCommandUnderstanding.Target.AIRPLANE, PersianCommandUnderstanding.Operation.ENABLE, "حالت پرواز"),
            Triple(PersianCommandUnderstanding.Target.LOCATION, PersianCommandUnderstanding.Operation.DISABLE, "موقعیت مکانی"),
            Triple(PersianCommandUnderstanding.Target.HOTSPOT, PersianCommandUnderstanding.Operation.ENABLE, "نقطه اتصال"),
            Triple(PersianCommandUnderstanding.Target.MOBILE_DATA, PersianCommandUnderstanding.Operation.DISABLE, "داده همراه")
        )
        cases.forEach { (target, operation, option) ->
            val message = PersianCommandUnderstanding.settingsActionMessage(target, operation)
            assertTrue(message.contains("خودتان تغییر دهید"))
            assertTrue(message.contains(option))
        }
        assertEquals(
            "تنظیمات بلوتوث باز شد.",
            PersianCommandUnderstanding.settingsActionMessage(
                PersianCommandUnderstanding.Target.BLUETOOTH,
                PersianCommandUnderstanding.Operation.OPEN
            )
        )
    }

    @Test fun rejectsModelProposedSpeakerphoneAndUnsupportedOperations() {
        val speaker = PersianCommandUnderstanding.understand("تماس رو بذار روی بلندگو")
        assertEquals(PersianCommandUnderstanding.Target.SPEAKERPHONE, speaker.target)
        assertFalse(PersianCommandUnderstanding.isCompatibleAction(speaker))

        val unsupportedModelAction = PersianCommandUnderstanding.Result(
            kind = PersianCommandUnderstanding.Kind.ACTION,
            target = PersianCommandUnderstanding.Target.SETTINGS,
            operation = PersianCommandUnderstanding.Operation.DISABLE
        )
        assertFalse(PersianCommandUnderstanding.isCompatibleAction(unsupportedModelAction))
    }


    @Test fun recoversPreviousModelAfterInterruptedImport() {
        val directory = java.nio.file.Files.createTempDirectory("assistant-model-recovery").toFile()
        try {
            val model = java.io.File(directory, "assistant-model.litertlm")
            val temporary = java.io.File(directory, "assistant-model.litertlm.tmp")
            val backup = java.io.File(directory, "assistant-model.litertlm.bak")
            backup.writeText("known-good-model")
            temporary.writeText("partial-new-model")

            assertTrue(LocalModelFileRecovery.recover(model, temporary, backup))

            assertEquals("known-good-model", model.readText())
            assertFalse(backup.exists())
            assertFalse(temporary.exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun restoresBackupWhenInstalledModelIsEmpty() {
        val directory = java.nio.file.Files.createTempDirectory("assistant-model-empty").toFile()
        try {
            val model = java.io.File(directory, "assistant-model.litertlm")
            val temporary = java.io.File(directory, "assistant-model.litertlm.tmp")
            val backup = java.io.File(directory, "assistant-model.litertlm.bak")
            model.createNewFile()
            backup.writeText("known-good-model")

            assertTrue(LocalModelFileRecovery.recover(model, temporary, backup))

            assertEquals("known-good-model", model.readText())
            assertFalse(backup.exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun keepsInstalledModelAndRemovesStaleImportArtifacts() {
        val directory = java.nio.file.Files.createTempDirectory("assistant-model-cleanup").toFile()
        try {
            val model = java.io.File(directory, "assistant-model.litertlm")
            val temporary = java.io.File(directory, "assistant-model.litertlm.tmp")
            val backup = java.io.File(directory, "assistant-model.litertlm.bak")
            model.writeText("current-model")
            temporary.writeText("partial-new-model")
            backup.writeText("older-model")

            assertTrue(LocalModelFileRecovery.recover(model, temporary, backup))

            assertEquals("current-model", model.readText())
            assertTrue(backup.exists())
            assertFalse(temporary.exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun restoresBackupWhenInstalledModelFailsToLoad() {
        val directory = java.nio.file.Files.createTempDirectory("assistant-model-fallback").toFile()
        try {
            val model = java.io.File(directory, "assistant-model.litertlm")
            val backup = java.io.File(directory, "assistant-model.litertlm.bak")
            val failed = java.io.File(directory, "assistant-model.litertlm.failed")
            model.writeText("broken-new-model")
            backup.writeText("known-good-model")

            assertTrue(LocalModelFileRecovery.restoreBackupAfterLoadFailure(model, backup, failed))

            assertEquals("known-good-model", model.readText())
            assertFalse(backup.exists())
            assertFalse(failed.exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun reportsModelImportRollbackWithoutClaimingMissingBackupWasRestored() {
        assertEquals(
            "مدل قبلی بازیابی شد.",
            LocalModelFileRecovery.installFailureRecoveryMessage(true, true)
        )
        assertEquals(
            "مدل قبلی‌ای وجود نداشت؛ فایل مدل ناموفق کنار گذاشته شد.",
            LocalModelFileRecovery.installFailureRecoveryMessage(false, true)
        )
        assertEquals(
            "بازیابی خودکار کامل نشد؛ فایل پشتیبان و فایل‌های باقی‌مانده حذف نشده‌اند.",
            LocalModelFileRecovery.installFailureRecoveryMessage(true, false)
        )
        assertEquals(
            "بازیابی خودکار کامل نشد؛ فایل پشتیبان و فایل‌های باقی‌مانده حذف نشده‌اند.",
            LocalModelFileRecovery.installFailureRecoveryMessage(false, false)
        )
    }

    @Test fun removesOrphanedTemporaryModelWhenNoPreviousModelExists() {
        val directory = java.nio.file.Files.createTempDirectory("assistant-model-orphan").toFile()
        try {
            val model = java.io.File(directory, "assistant-model.litertlm")
            val temporary = java.io.File(directory, "assistant-model.litertlm.tmp")
            val backup = java.io.File(directory, "assistant-model.litertlm.bak")
            temporary.writeText("incomplete-model")

            assertTrue(LocalModelFileRecovery.recover(model, temporary, backup))

            assertFalse(model.exists())
            assertFalse(temporary.exists())
        } finally {
            directory.deleteRecursively()
        }
    }




    @Test fun parsesPersianVolumeAndBrightnessPercentages() {
        assertEquals(50, PersianCommandParameters.parseVolumePercent("صدا رو روی ۵۰ درصد تنظیم کن"))
        assertEquals(25, PersianCommandParameters.parseVolumePercent("صدای رسانه رو بیست و پنج درصد کن"))
        assertEquals(55, PersianCommandParameters.parseVolumePercent("صدا رو پنجاه و پنج درصد کن"))
        assertEquals(155, PersianCommandParameters.parseSpokenNumber("صد و پنجاه و پنج"))
        assertEquals(235, PersianCommandParameters.parseSpokenNumber("دویست و سی و پنج"))
        assertEquals(null, PersianCommandParameters.parseSpokenNumber("صد و صد و صد"))
        assertEquals(40, PersianCommandParameters.parseVolumePercent("نور صفحه رو ۴۰٪ کن"))
        assertEquals(null, PersianCommandParameters.parseVolumePercent("صدا رو ۱۰۱ درصد کن"))
        assertEquals(null, PersianCommandParameters.parseVolumePercent("صدا رو زیاد کن"))
    }

    @Test fun understandsNaturalPercentageCommandsForVolumeAndBrightness() {
        val volume = PersianCommandUnderstanding.understand("صدا رو ۵۰ درصد کن")
        assertEquals(PersianCommandUnderstanding.Kind.ACTION, volume.kind)
        assertEquals(PersianCommandUnderstanding.Target.VOLUME, volume.target)
        assertEquals(PersianCommandUnderstanding.Operation.SET, volume.operation)
        assertTrue(PersianCommandUnderstanding.isCompatibleAction(volume))

        val brightness = PersianCommandUnderstanding.understand("نور صفحه رو چهل درصد کن")
        assertEquals(PersianCommandUnderstanding.Kind.ACTION, brightness.kind)
        assertEquals(PersianCommandUnderstanding.Target.BRIGHTNESS, brightness.target)
        assertEquals(PersianCommandUnderstanding.Operation.SET, brightness.operation)
        assertTrue(PersianCommandUnderstanding.isCompatibleAction(brightness))
    }

    @Test fun interpretsColloquialDesiredStatesWithoutMistakingThemForRefusals() {
        val cases = listOf(
            "نمیخوام وای فای خاموش بشه" to PersianCommandUnderstanding.Operation.ENABLE,
            "وای فای روشن نشه" to PersianCommandUnderstanding.Operation.DISABLE,
            "وای فای خاموش نشه" to PersianCommandUnderstanding.Operation.ENABLE
        )
        cases.forEach { (phrase, expectedOperation) ->
            val result = PersianCommandUnderstanding.understand(phrase)
            assertEquals(phrase, PersianCommandUnderstanding.Kind.ACTION, result.kind)
            assertEquals(phrase, PersianCommandUnderstanding.Target.WIFI, result.target)
            assertEquals(phrase, expectedOperation, result.operation)
            assertTrue(phrase, PersianCommandUnderstanding.isCompatibleAction(result))
        }
        assertEquals(
            PersianCommandUnderstanding.Kind.NEGATED,
            PersianCommandUnderstanding.understand("نمیخوام وای فای روشن بشه").kind
        )
        assertEquals(
            PersianCommandUnderstanding.Kind.NEGATED,
            PersianCommandUnderstanding.understand("وای فای رو خاموش نکن").kind
        )
    }

    @Test fun parsesCompoundSpokenTimerAndHalfHourAlarm() {
        assertEquals(25 * 60, PersianCommandParameters.parseTimerSeconds("برای بیست و پنج دقیقه تایمر بذار"))
        assertEquals(7 to 30, PersianCommandParameters.parseAlarmTime("برای ساعت هفت و نیم آلارم بذار"))
        assertEquals(23 to 30, PersianCommandParameters.parseAlarmTime("ساعت بیست و سه و نیم"))
        assertEquals(null, PersianCommandParameters.parseAlarmTime("ساعت بیست و پنج و نیم"))
    }



    @Test fun recognizesLongPoliteAppLaunchRequests() {
        val phrases = listOf(
            "میشه تلگرام رو برام باز کنی؟",
            "لطفاً میشه تلگرام رو برام باز کنی؟",
            "میشه لطفا لطفاً تلگرام رو برام باز کنی؟",
            "می‌تونی لطفاً دوربین رو اجرا کنی؟",
            "برو تو تلگرام",
            "برو داخل دوربین",
            "وارد تلگرام شو"
        )
        phrases.forEach { phrase ->
            assertTrue(phrase, PersianIntentEngine.isAppLaunchRequest(phrase))
        }
    }



    @Test fun recognizesAdditionalMobileDataPhrases() {
        val off = PersianCommandUnderstanding.understand("دیتا موبایل رو خاموش کن")
        assertEquals(PersianCommandUnderstanding.Kind.ACTION, off.kind)
        assertEquals(PersianCommandUnderstanding.Target.MOBILE_DATA, off.target)
        assertEquals(PersianCommandUnderstanding.Operation.DISABLE, off.operation)
        assertTrue(PersianCommandUnderstanding.isCompatibleAction(off))

        val on = PersianCommandUnderstanding.understand("اینترنت موبایل رو وصل کن")
        assertEquals(PersianCommandUnderstanding.Target.MOBILE_DATA, on.target)
        assertEquals(PersianCommandUnderstanding.Operation.ENABLE, on.operation)
        assertTrue(PersianCommandUnderstanding.isCompatibleAction(on))
    }



    @Test fun resolvesPersianAlarmDayPeriodsCorrectly() {
        assertEquals(7, PersianCommandParameters.resolveAlarmHour(7, "ساعت هفت صبح"))
        assertEquals(19, PersianCommandParameters.resolveAlarmHour(7, "ساعت هفت شب"))
        assertEquals(14, PersianCommandParameters.resolveAlarmHour(2, "ساعت دو ظهر"))
        assertEquals(18, PersianCommandParameters.resolveAlarmHour(6, "ساعت شش عصر"))
        assertEquals(12, PersianCommandParameters.resolveAlarmHour(12, "ساعت دوازده ظهر"))
        assertEquals(0, PersianCommandParameters.resolveAlarmHour(12, "ساعت دوازده شب"))
        assertEquals(null, PersianCommandParameters.resolveAlarmHour(7, "ساعت هفت"))
        assertEquals(null, PersianCommandParameters.resolveAlarmHour(7, "ساعت هفت صبح شب"))
        assertEquals(null, PersianCommandParameters.resolveAlarmHour(19, "ساعت نوزده صبح"))
        assertEquals(null, PersianCommandParameters.resolveAlarmHour(13, "ساعت سیزده شب"))
        assertEquals(null, PersianCommandParameters.resolveAlarmHour(23, "ساعت بیست و سه ظهر"))
        assertEquals(null, PersianCommandParameters.resolveAlarmHour(0, "ساعت صفر عصر"))
        assertEquals(null, PersianCommandParameters.resolveAlarmHour(24, "ساعت بیست و چهار"))
    }


    @Test fun recognizesBroadPersianColloquialVocabulary() {
        val cases = listOf(
            "وایرلس رو وصل کن" to (PersianCommandUnderstanding.Target.WIFI to PersianCommandUnderstanding.Operation.ENABLE),
            "شبکه وای فای رو قطع کن" to (PersianCommandUnderstanding.Target.WIFI to PersianCommandUnderstanding.Operation.DISABLE),
            "نت گوشی رو وصل کن" to (PersianCommandUnderstanding.Target.MOBILE_DATA to PersianCommandUnderstanding.Operation.ENABLE),
            "دیتای گوشی رو خاموش کن" to (PersianCommandUnderstanding.Target.MOBILE_DATA to PersianCommandUnderstanding.Operation.DISABLE),
            "دندونه آبی رو روشن کن" to (PersianCommandUnderstanding.Target.BLUETOOTH to PersianCommandUnderstanding.Operation.ENABLE),
            "مود پرواز رو فعال کن" to (PersianCommandUnderstanding.Target.AIRPLANE to PersianCommandUnderstanding.Operation.ENABLE),
            "جی پی اس رو روشن کن" to (PersianCommandUnderstanding.Target.LOCATION to PersianCommandUnderstanding.Operation.ENABLE),
            "سیو باتری رو باز کن" to (PersianCommandUnderstanding.Target.BATTERY to PersianCommandUnderstanding.Operation.OPEN),
            "اینترنت اشتراکی رو فعال کن" to (PersianCommandUnderstanding.Target.HOTSPOT to PersianCommandUnderstanding.Operation.ENABLE),
            "زبان موبایل رو باز کن" to (PersianCommandUnderstanding.Target.LANGUAGE to PersianCommandUnderstanding.Operation.OPEN),
            "تاریخ و زمان رو باز کن" to (PersianCommandUnderstanding.Target.DATE_TIME to PersianCommandUnderstanding.Operation.OPEN),
            "امکانات دسترسی رو باز کن" to (PersianCommandUnderstanding.Target.ACCESSIBILITY to PersianCommandUnderstanding.Operation.OPEN),
            "لیست برنامه ها رو نشون بده" to (PersianCommandUnderstanding.Target.APPS to PersianCommandUnderstanding.Operation.OPEN),
            "تنظیمات خصوصی رو باز کن" to (PersianCommandUnderstanding.Target.PRIVACY to PersianCommandUnderstanding.Operation.OPEN),
            "حجم صدا رو ببر بالا" to (PersianCommandUnderstanding.Target.VOLUME to PersianCommandUnderstanding.Operation.INCREASE),
            "نور ال سی دی رو زیاد کن" to (PersianCommandUnderstanding.Target.BRIGHTNESS to PersianCommandUnderstanding.Operation.INCREASE),
            "اپ دوربین رو بیار بالا" to (PersianCommandUnderstanding.Target.CAMERA to PersianCommandUnderstanding.Operation.OPEN),
            "پلیر موسیقی رو باز کن" to (PersianCommandUnderstanding.Target.MUSIC to PersianCommandUnderstanding.Operation.OPEN),
            "نقشه گوگل رو باز کن" to (PersianCommandUnderstanding.Target.MAPS to PersianCommandUnderstanding.Operation.OPEN),
            "زنگ ساعت رو برای هفت صبح تنظیم کن" to (PersianCommandUnderstanding.Target.ALARM to PersianCommandUnderstanding.Operation.SET),
            "برنامه تماس رو باز کن" to (PersianCommandUnderstanding.Target.PHONE to PersianCommandUnderstanding.Operation.OPEN),
            "صندوق پیامک رو باز کن" to (PersianCommandUnderstanding.Target.MESSAGES to PersianCommandUnderstanding.Operation.OPEN),
            "تقویم گوشی رو باز کن" to (PersianCommandUnderstanding.Target.CALENDAR to PersianCommandUnderstanding.Operation.OPEN),
            "دفتر تلفن رو باز کن" to (PersianCommandUnderstanding.Target.CONTACTS to PersianCommandUnderstanding.Operation.OPEN),
            "فایل منیجر رو باز کن" to (PersianCommandUnderstanding.Target.FILES to PersianCommandUnderstanding.Operation.OPEN),
            "زمان سنج رو باز کن" to (PersianCommandUnderstanding.Target.TIMER to PersianCommandUnderstanding.Operation.OPEN),
            "تنظیمات موبایل رو باز کن" to (PersianCommandUnderstanding.Target.SETTINGS to PersianCommandUnderstanding.Operation.OPEN)
        )
        cases.forEach { (phrase, expected) ->
            val actual = PersianCommandUnderstanding.understand(phrase)
            assertEquals(phrase, PersianCommandUnderstanding.Kind.ACTION, actual.kind)
            assertEquals(phrase, expected.first, actual.target)
            assertEquals(phrase, expected.second, actual.operation)
            assertTrue("$phrase -> $actual", PersianCommandUnderstanding.isCompatibleAction(actual))
        }
    }

    @Test fun ambiguousGenericInternetVocabularyStillAsksForClarification() {
        listOf("نت رو وصل کن", "اینترنت رو قطع کن").forEach { phrase ->
            assertEquals(
                phrase,
                PersianCommandUnderstanding.Kind.AMBIGUOUS,
                PersianCommandUnderstanding.understand(phrase).kind
            )
        }
    }

    @Test fun canonicalizationNormalizesCommonSpokenPersianObjectSuffixes() {
        val phrases = listOf(
            "بلوتوثو روشن کن" to "بلوتوث را روشن کن",
            "اینترنتو قطع کن" to "اینترنت را قطع کن",
            "دیتامو روشن کن" to "دیتا را روشن کن",
            "نور گوشیمو زیاد کن" to "نور گوشی را زیاد کن",
            "فایل رو باز کن" to "فایل را باز کن"
        )
        phrases.forEach { (raw, expected) ->
            assertTrue(raw, PersianIntentEngine.canonicalize(raw).contains(expected))
        }
    }

    @Test fun resolvesContextualPersianFollowUpsAgainstThePreviousTarget() {
        val wifi = PersianCommandUnderstanding.understand("وای فای را روشن کن")
        assertEquals(PersianCommandUnderstanding.Target.WIFI, wifi.target)

        val followUp = PersianCommandUnderstanding.understand("همون رو خاموش کن", wifi.target)
        assertEquals(PersianCommandUnderstanding.Kind.ACTION, followUp.kind)
        assertEquals(PersianCommandUnderstanding.Target.WIFI, followUp.target)
        assertEquals(PersianCommandUnderstanding.Operation.DISABLE, followUp.operation)

        val unsupported = PersianCommandUnderstanding.understand("همون را زیاد کن", wifi.target)
        assertEquals(PersianCommandUnderstanding.Kind.AMBIGUOUS, unsupported.kind)

        val volume = PersianCommandUnderstanding.understand("صدا را زیاد کن")
        val volumeFollowUp = PersianCommandUnderstanding.understand("همون را کمتر کن", volume.target)
        assertEquals(PersianCommandUnderstanding.Kind.ACTION, volumeFollowUp.kind)
        assertEquals(PersianCommandUnderstanding.Target.VOLUME, volumeFollowUp.target)
        assertEquals(PersianCommandUnderstanding.Operation.DECREASE, volumeFollowUp.operation)

        val noContext = PersianCommandUnderstanding.understand("همون رو خاموش کن")
        assertEquals(PersianCommandUnderstanding.Kind.AMBIGUOUS, noContext.kind)
    }

    @Test fun normalizerIsStableAcrossOneThousandPersianTranscriptVariants() {
        val targets = listOf(
            "وای فای", "بلوتوث", "اینترنت", "دیتا", "دوربین", "تنظیمات",
            "موسیقی", "نقشه", "تقویم", "مخاطبین", "فایل", "باتری", "روشنایی",
            "صدا", "پیامک", "تماس", "موقعیت مکانی", "هات اسپات", "تایمر", "آلارم"
        )
        val wrappers = listOf(
            "%s رو باز کن", "لطفاً %s را باز کن", "میشه %s رو باز کنی؟",
            "%s رو اجرا کن", "برو داخل %s", "لطفا %s را نمایش بده",
            "میخوام %s رو ببینم", "خواهش می‌کنم %s رو باز کن",
            "%s رو برام بیار بالا", "امکانش هست %s رو باز کنی؟",
            "لطفاً برنامه %s رو اجرا کن", "میشه لطف کنی %s رو بیاری؟",
            "الان %s رو بازش کن", "برای من %s رو باز کن",
            "می‌تونی %s رو بیاری بالا؟", "لطفا برو توی %s",
            "برو تو %s لطفا", "وارد %s شو لطفا",
            "می‌خوام وارد %s بشم", "صفحه %s رو نشون بده",
            "صفحه مربوط به %s رو باز کن", "بخش %s رو بیار",
            "بخش %s رو باز کن", "قسمت %s رو نمایش بده",
            "میشه قسمت %s رو نشون بدی؟", "لطفا قسمت %s رو بیار",
            "منو ببر به %s", "به بخش %s برو",
            "می‌خوام %s رو داشته باشم", "برنامه %s رو بالا بیار",
            "اپلیکیشن %s رو باز کن", "اپ %s رو اجرا کن",
            "لطفاً اپ %s رو باز کن", "میشه اپ %s رو اجرا کنی؟",
            "%s رو میاری بالا؟", "لطفا %s رو بیار بالا",
            "می‌شه %s رو بازش کنی", "می‌تونی %s رو بازش کنی",
            "زحمت می‌کشی %s رو باز کنی؟", "اگه میشه %s رو باز کن",
            "اگه ممکنه %s رو اجرا کن", "لطفاً برو داخل %s",
            "برو به برنامه %s", "برنامه %s رو بیار جلو",
            "می‌خوام برنامه %s اجرا بشه", "کاری کن %s باز بشه",
            "کاری کن که %s نمایش داده بشه", "لطفاً %s رو بیار روی صفحه",
            "%s رو روی صفحه بیار", "می‌خوام صفحه %s باز بشه",
            "میشه صفحه %s رو باز کنی؟", "بخش مربوط به %s رو باز کن",
            "لطفا وارد بخش %s شو", "برو سراغ %s"
        )
        var count = 0
        targets.forEach { target ->
            wrappers.forEach { wrapper ->
                val phrase = wrapper.format(target)
                val normalized = PersianTextNormalizer.normalize(phrase)
                assertTrue(phrase, normalized.isNotBlank())
                assertEquals(phrase, normalized, PersianTextNormalizer.normalize(normalized))
                count++
            }
        }
        assertEquals(targets.size * wrappers.size, count)
        assertTrue(count >= 1000)
    }

    @Test fun plansTwentyExplicitlySequencedPersianActions() {
        val steps = listOf(
            "باز کن دوربین", "باز کن تقویم", "باز کن نقشه", "باز کن تنظیمات",
            "باز کن مخاطبین", "باز کن فایل های من", "باز کن ساعت", "باز کن ماشین حساب",
            "باز کن پیامک", "باز کن تلفن", "باز کن موسیقی", "باز کن مرورگر",
            "باز کن گالری", "باز کن دوربین", "باز کن تقویم", "باز کن نقشه",
            "باز کن تنظیمات", "باز کن مخاطبین", "باز کن فایل های من", "باز کن ساعت"
        )
        val phrase = steps.joinToString(" و بعد ") 
        assertEquals(20, AssistantCommandPlanner.createPlan(phrase)?.size)
        assertEquals(null, AssistantCommandPlanner.createPlan((steps + "باز کن دوربین").joinToString(" و بعد ")))
    }

    @Test fun canonicalizesMoreAttachedPersianObjectSuffixes() {
        val cases = listOf(
            "تقویمو باز کن" to "تقویم را باز کن",
            "پیامکو باز کن" to "پیامک را باز کن",
            "باتریمو نشون بده" to "باتری را نشون بده",
            "موزیکو پخش کن" to "موزیک را پخش کن",
            "آلارمو تنظیم کن" to "آلارم را تنظیم کن",
            "تایمرو باز کن" to "تایمر را باز کن",
            "گالریو باز کن" to "گالری را باز کن",
            "مرورگرو باز کن" to "مرورگر را باز کن"
        )
        cases.forEach { (raw, expected) ->
            assertTrue(raw, PersianIntentEngine.canonicalize(raw).contains(expected))
        }
    }

    @Test fun neverExecutesOnlyOneBranchOfAnUnsupportedConditionalCommand() {
        val phrases = listOf(
            "اگر وای فای وصل بود دوربین رو باز کن",
            "دوربین رو باز کن اگر شارژ کم بود",
            "در صورتی که بلوتوث روشن بود نقشه رو باز کن",
            "به شرطی که اینترنت وصل بود مرورگر رو اجرا کن",
            "دوربین رو باز کن وگرنه تنظیمات رو باز کن"
        )
        phrases.forEach { phrase ->
            assertEquals(
                phrase,
                PersianCommandUnderstanding.Kind.AMBIGUOUS,
                PersianCommandUnderstanding.understand(phrase).kind
            )
        }
    }

    @Test fun speechSelectorCollapsesEquivalentColloquialPersianHypotheses() {
        val selected = PersianTranscriptSelector.select(
            listOf("بلوتوثو روشن کن", "بلوتوث رو روشن کن")
        )
        assertEquals("بلوتوثو روشن کن", selected)
    }

    @Test fun speechSelectorRejectsConflictingIntentEvenWhenOnePhraseIsMorePolite() {
        assertEquals(
            null,
            PersianTranscriptSelector.select(
                listOf("لطفاً وای فای رو روشن کن", "وای فای رو خاموش کن")
            )
        )
    }


    @Test fun classifiesAtLeastOneThousandFormalColloquialAndLongPersianCommands() {
        val targets = listOf(
            "وای فای" to PersianCommandUnderstanding.Target.WIFI,
            "داده همراه" to PersianCommandUnderstanding.Target.MOBILE_DATA,
            "بلوتوث" to PersianCommandUnderstanding.Target.BLUETOOTH,
            "حالت پرواز" to PersianCommandUnderstanding.Target.AIRPLANE,
            "موقعیت مکانی" to PersianCommandUnderstanding.Target.LOCATION,
            "باتری" to PersianCommandUnderstanding.Target.BATTERY,
            "هات اسپات" to PersianCommandUnderstanding.Target.HOTSPOT,
            "زبان گوشی" to PersianCommandUnderstanding.Target.LANGUAGE,
            "تاریخ و زمان" to PersianCommandUnderstanding.Target.DATE_TIME,
            "دسترسی پذیری" to PersianCommandUnderstanding.Target.ACCESSIBILITY,
            "مدیریت برنامه" to PersianCommandUnderstanding.Target.APPS,
            "حریم خصوصی" to PersianCommandUnderstanding.Target.PRIVACY,
            "صدا" to PersianCommandUnderstanding.Target.VOLUME,
            "روشنایی" to PersianCommandUnderstanding.Target.BRIGHTNESS,
            "دوربین" to PersianCommandUnderstanding.Target.CAMERA,
            "موسیقی" to PersianCommandUnderstanding.Target.MUSIC,
            "نقشه" to PersianCommandUnderstanding.Target.MAPS,
            "آلارم" to PersianCommandUnderstanding.Target.ALARM,
            "تلفن" to PersianCommandUnderstanding.Target.PHONE,
            "پیامک" to PersianCommandUnderstanding.Target.MESSAGES,
            "تقویم" to PersianCommandUnderstanding.Target.CALENDAR,
            "مخاطبین" to PersianCommandUnderstanding.Target.CONTACTS,
            "فایل ها" to PersianCommandUnderstanding.Target.FILES,
            "تایمر" to PersianCommandUnderstanding.Target.TIMER,
            "تنظیمات" to PersianCommandUnderstanding.Target.SETTINGS
        )
        val templates = listOf(
            "%s را باز کن",
            "%s رو باز کن",
            "لطفاً %s را باز کن",
            "لطفا %s رو باز کن",
            "میشه %s رو باز کنی؟",
            "می‌شود لطفاً %s را باز کنید؟",
            "خواهش می‌کنم %s را باز کنید",
            "زحمت می‌کشی %s رو باز کنی؟",
            "امکانش هست %s رو باز کنی؟",
            "برام %s رو باز کن",
            "برای من %s را باز کن",
            "لطفاً برای من %s را باز کنید",
            "میشه لطف کنی %s رو باز کنی؟",
            "الان %s رو باز کن",
            "همین الان لطفاً %s را باز کن",
            "می‌خوام %s رو باز کنم",
            "می‌خواهم %s را باز کنید",
            "برو تو %s",
            "برو داخل %s",
            "لطفاً برو داخل %s",
            "برو توی %s لطفاً",
            "وارد %s شو",
            "لطفاً وارد بخش %s شو",
            "صفحه %s را باز کن",
            "صفحه %s رو باز کن",
            "صفحه مربوط به %s را نمایش بده",
            "بخش %s رو نشون بده",
            "لطفاً بخش %s را نمایش بده",
            "قسمت %s را باز کن",
            "قسمت مربوط به %s رو باز کن",
            "میشه قسمت %s رو نشون بدی؟",
            "خواهشمندم بخش %s را باز کنید",
            "لطفاً بخش مربوط به %s را باز نمایید",
            "می‌تونی صفحه %s رو باز کنی؟",
            "می‌توانید صفحه %s را باز کنید؟",
            "لطفاً همین بخش %s را باز کن",
            "برای انجام کارم بخش %s رو باز کن",
            "اول لطفاً صفحه %s رو باز کن",
            "اگر ممکنه بخش %s را باز کنید",
            "ممنون می‌شم %s رو باز کنی"
        )
        assertEquals(40, templates.size)
        var samples = 0
        targets.forEach { (targetName, expectedTarget) ->
            templates.forEach { template ->
                val phrase = template.format(targetName)
                val result = PersianCommandUnderstanding.understand(phrase)
                assertEquals(phrase, PersianCommandUnderstanding.Kind.ACTION, result.kind)
                assertEquals(phrase, expectedTarget, result.target)
                assertEquals(phrase, PersianCommandUnderstanding.Operation.OPEN, result.operation)
                assertTrue(phrase, PersianCommandUnderstanding.isCompatibleAction(result))
                samples++
            }
        }
        assertEquals(1000, samples)
    }

    @Test fun parsesPersianConditionalBranchesWithoutExecutingThem() {
        val first = PersianCommandUnderstanding.parseConditional(
            "اگر وای فای روشن بود، بلوتوث را خاموش کن وگرنه دوربین را باز کن"
        )
        assertEquals("وای فای روشن بود", first?.condition)
        assertEquals("بلوتوث را خاموش کن", first?.whenTrue)
        assertEquals("دوربین را باز کن", first?.whenFalse)

        val second = PersianCommandUnderstanding.parseConditional(
            "چنانچه شارژ کم است آن وقت حالت ذخیره باتری را فعال کن"
        )
        assertEquals("شارژ کم است", second?.condition)
        assertEquals("حالت ذخیره باتری را فعال کن", second?.whenTrue)
    }

    @Test fun resolvesEllipticalPersianFragmentsUsingThePreviousTarget() {
        val wifi = PersianCommandUnderstanding.understand("وای فای را روشن کن")
        assertEquals(
            PersianCommandUnderstanding.Operation.DISABLE,
            PersianCommandUnderstanding.understand("همون رو خاموش", wifi.target).operation
        )
        val volume = PersianCommandUnderstanding.understand("صدا را زیاد کن")
        assertEquals(
            PersianCommandUnderstanding.Operation.DECREASE,
            PersianCommandUnderstanding.understand("همونو کمتر", volume.target).operation
        )
        assertEquals(
            PersianCommandUnderstanding.Operation.ENABLE,
            PersianCommandUnderstanding.understand("قبلی روشن", wifi.target).operation
        )
    }

    @Test fun recognizesPersianCorrectionsAndConversationControls() {
        val corrected = PersianCommandUnderstanding.understand(
            "نه منظورم اینه که بلوتوث رو خاموش کن"
        )
        assertEquals(PersianCommandUnderstanding.Kind.ACTION, corrected.kind)
        assertEquals(PersianCommandUnderstanding.Target.BLUETOOTH, corrected.target)
        assertEquals(PersianCommandUnderstanding.Operation.DISABLE, corrected.operation)
        assertTrue(PersianCommandUnderstanding.isCancelFollowUp("اون رو لغو کن"))
        assertTrue(PersianCommandUnderstanding.isNextFollowUp("بعدش"))
        assertTrue(PersianCommandUnderstanding.isCorrection("نه منظورم اینه که صدا رو کم کن"))
    }

    @Test fun parsesSpokenOrdinalContactChoicesWithoutGuessing() {
        assertEquals(0, PersianCommandParameters.parseContactChoiceIndex("اولی"))
        assertEquals(1, PersianCommandParameters.parseContactChoiceIndex("دومی"))
        assertEquals(2, PersianCommandParameters.parseContactChoiceIndex("شماره سه"))
        assertEquals(4, PersianCommandParameters.parseContactChoiceIndex("گزینه پنجم"))
        assertEquals(null, PersianCommandParameters.parseContactChoiceIndex("علی"))
    }

    @Test fun extractsOnlyExplicitlyQuotedOutgoingSmsBody() {
        assertEquals(
            "سلام خوبی",
            PersianCommandParameters.extractQuotedMessageBody("برو متن \"سلام خوبی\" رو برای علی ارسال کن")
        )
        assertEquals(
            "سلام خوبی",
            PersianCommandParameters.extractQuotedMessageBody("متن «سلام خوبی» را برای علی بفرست")
        )
        assertEquals(null, PersianCommandParameters.extractQuotedMessageBody("برای علی پیامک بفرست"))
        assertEquals("علی", PersianCommandParameters.extract("برو متن \"سلام خوبی\" رو برای علی ارسال کن").recipient)
    }

    @Test fun extractsPersianAppContactNumberTimeDestinationAndCondition() {
        val app = PersianCommandParameters.extract("برنامه واتساپ را باز کن")
        assertEquals("واتساپ", app.appName)

        val contact = PersianCommandParameters.extract("برای علی پیامک بفرست")
        assertEquals("علی", contact.recipient)

        val phone = PersianCommandParameters.extract("با شماره ۱۲۵ تماس بگیر")
        assertEquals("125", phone.number)

        val timer = PersianCommandParameters.extract("برای بیست و پنج دقیقه تایمر بذار")
        assertEquals(25 * 60, timer.timerSeconds)
        assertEquals(25, timer.numericValue)

        val route = PersianCommandParameters.extract("مسیریاب را تا فرودگاه باز کن")
        assertEquals("فرودگاه", route.destination)

        val conditional = PersianCommandParameters.extract(
            "اگر شارژ کم بود، حالت ذخیره باتری را فعال کن"
        )
        assertEquals("شارژ کم بود", conditional.condition)
    }



    @Test fun resolvesPronounReferencesToTheMostRecentLaunchedApp() {
        assertEquals("واتساپ", PersianCommandParameters.extractAppName("برنامه واتساپ را باز کن"))
        assertEquals(null, PersianCommandParameters.extractAppName("تنظیمات را باز کن"))
        assertEquals("تلگرام", PersianCommandParameters.extractAppName("برو توی تلگرام"))
        assertEquals(
            "تلگرام",
            PersianCommandParameters.extractAppName("میشه تلگرام رو برام باز کنی؟")
        )
        val followUp = PersianCommandUnderstanding.understand(
            "همون رو باز کن",
            previousAppName = "تلگرام"
        )
        assertEquals(PersianCommandUnderstanding.Kind.APP_LAUNCH, followUp.kind)
        assertEquals("برنامه تلگرام را باز کن", followUp.normalizedCommand)
        assertEquals(
            PersianCommandUnderstanding.Kind.AMBIGUOUS,
            PersianCommandUnderstanding.understand("همون رو باز کن").kind
        )
    }


    @Test fun asksInsteadOfGuessingWhenTheTargetWordIsCutOff() {
        val result = PersianCommandUnderstanding.understand("بلوتو")
        assertEquals(PersianCommandUnderstanding.Kind.AMBIGUOUS, result.kind)
        assertTrue(result.clarification.orEmpty().contains("بلوتوث"))
    }

    @Test fun asksInsteadOfGuessingWhenOnlyATargetWasSpoken() {
        listOf("بلوتوث", "وای فای", "تنظیمات", "دوربین").forEach { phrase ->
            val result = PersianCommandUnderstanding.understand(phrase)
            assertEquals(phrase, PersianCommandUnderstanding.Kind.AMBIGUOUS, result.kind)
            assertTrue(phrase, result.clarification.orEmpty().isNotBlank())
        }
    }

    @Test fun asksInsteadOfGuessingWhenTheActionVerbIsCutOffOrMissingItsTarget() {
        listOf("خاموش ک", "روشن کن", "وای فای رو خاموش").forEach { phrase ->
            val result = PersianCommandUnderstanding.understand(phrase)
            assertEquals(phrase, PersianCommandUnderstanding.Kind.AMBIGUOUS, result.kind)
            assertTrue(phrase, result.clarification.orEmpty().isNotBlank())
        }
    }

    @Test fun resolvesShortContextualStateFragmentsWithoutInventingAnOperation() {
        val wifi = PersianCommandUnderstanding.Target.WIFI
        val volume = PersianCommandUnderstanding.Target.VOLUME
        assertEquals(
            PersianCommandUnderstanding.Operation.DISABLE,
            PersianCommandUnderstanding.understand("همون رو خاموش", wifi).operation
        )
        assertEquals(
            PersianCommandUnderstanding.Operation.ENABLE,
            PersianCommandUnderstanding.understand("قبلی روشن", wifi).operation
        )
        assertEquals(
            PersianCommandUnderstanding.Operation.DECREASE,
            PersianCommandUnderstanding.understand("همونو کمتر", volume).operation
        )
    }

    @Test fun retainsExplicitCompleteTimerAndAlarmRequestsAfterClarificationGuard() {
        val timer = PersianCommandUnderstanding.understand("تایمر پنج دقیقه")
        assertEquals(PersianCommandUnderstanding.Kind.ACTION, timer.kind)
        assertEquals(PersianCommandUnderstanding.Operation.SET, timer.operation)

        val alarm = PersianCommandUnderstanding.understand("آلارم ساعت ۷:۳۰ صبح بذار")
        assertEquals(PersianCommandUnderstanding.Kind.ACTION, alarm.kind)
        assertEquals(PersianCommandUnderstanding.Operation.SET, alarm.operation)
    }

    @Test fun doesNotPromoteUnknownOrPartialSpeechToAnActionableTarget() {
        listOf("بلوتو", "وای فای رو خاموش", "خاموش ک").forEach { phrase ->
            val result = PersianCommandUnderstanding.understand(phrase)
            assertFalse(phrase, result.kind == PersianCommandUnderstanding.Kind.ACTION)
            assertFalse(phrase, PersianCommandUnderstanding.isCompatibleAction(result))
        }
    }


    @Test fun recognizesCurrentDeviceDateAndTimeQuestionsInPersian() {
        listOf(
            "الان ساعت چنده؟",
            "امروز چندمه؟",
            "امروز چه روزیه؟",
            "تاریخ امروز رو بگو",
            "روز و ماه و سال چیه؟",
            "تاریخ و زمان گوشی رو اعلام کن",
            "ساعت گوشی چنده"
        ).forEach { phrase ->
            assertTrue(phrase, PersianCommandUnderstanding.isDateTimeQuestion(phrase))
        }
    }

    @Test fun doesNotConfuseDateTimeQuestionsWithChangingDateSettings() {
        listOf(
            "تنظیمات تاریخ را باز کن",
            "تاریخ تولد علی چیست؟",
            "برای فردا ساعت هفت زنگ بگذار"
        ).forEach { phrase ->
            assertFalse(phrase, PersianCommandUnderstanding.isDateTimeQuestion(phrase))
        }
    }

    @Test fun distinguishesDayOfMonthFromWeekdayQuestions() {
        listOf(
            "امروز چه روزیه؟",
            "امروز چندمه؟",
            "امروز بیستو یکم هست",
            "امروز بیستویکم هست",
            "امروز بیست و یکم است",
            "امروز ۲۱ هست",
            "امروز روز چندمه؟",
            "امروز چندم ماهه؟"
        ).forEach { phrase ->
            assertTrue(phrase, PersianCommandUnderstanding.isDateTimeQuestion(phrase))
            assertTrue(phrase, PersianCommandUnderstanding.isDayOfMonthQuestion(phrase))
            assertFalse(phrase, PersianCommandUnderstanding.isWeekdayQuestion(phrase))
        }
        listOf("امروز چندشنبه است؟", "امروز چه روزی از هفته است؟").forEach { phrase ->
            assertTrue(phrase, PersianCommandUnderstanding.isDateTimeQuestion(phrase))
            assertTrue(phrase, PersianCommandUnderstanding.isWeekdayQuestion(phrase))
            assertFalse(phrase, PersianCommandUnderstanding.isDayOfMonthQuestion(phrase))
        }
    }

    @Test fun formatsPersianOrdinalDayNamesNaturally() {
        assertEquals("یکم", DeviceDateTime.persianOrdinalDay(1))
        assertEquals("بیستم", DeviceDateTime.persianOrdinalDay(20))
        assertEquals("بیست‌ویکم", DeviceDateTime.persianOrdinalDay(21))
        assertEquals("سی‌ویکم", DeviceDateTime.persianOrdinalDay(31))
    }

    @Test fun recognizesManyNaturalPersianCurrentDateAndTimeQuestionForms() {
        listOf(
            "امروز تاریخ چنده؟",
            "چندمه؟",
            "چه روزیه؟",
            "تاریخ چیه؟",
            "تاریخ امروز چیه",
            "الان تاریخ چنده",
            "الان چه روزیه؟",
            "امروز چندم ماهیم؟",
            "روز ماه چنده؟",
            "امروز چه ماهی هستیم؟",
            "الان تو چه ماهی هستیم",
            "سال چنده؟",
            "امسال چندیم؟",
            "الان چه سالیه؟",
            "تاریخ شمسی امروز رو بگو",
            "تاریخ میلادی امروز چیه",
            "امروز به میلادی چندمه؟",
            "بهم بگو امروز چندمه",
            "لطفا تاریخ امروز رو اعلام کن",
            "ساعت الان چنده؟",
            "الان چه ساعتیه؟",
            "وقت چنده؟",
            "امروز چه روزی از هفته است؟"
        ).forEach { phrase ->
            assertTrue("Should recognize: $phrase", PersianCommandUnderstanding.isDateTimeQuestion(phrase))
        }
    }

    @Test fun rejectsDateRelatedCommandsAndHistoricalQuestions() {
        listOf(
            "تنظیمات تاریخ را باز کن",
            "تاریخ گوشی را تغییر بده",
            "برای فردا ساعت هفت زنگ بگذار",
            "تاریخ تولد علی چیست؟",
            "علی چه سالی متولد شده؟",
            "یادآور برای فردا تنظیم کن"
        ).forEach { phrase ->
            assertFalse("Should not recognize: $phrase", PersianCommandUnderstanding.isDateTimeQuestion(phrase))
        }
    }



    @Test fun normalizesRealisticPersianSpeechRecognizerVariants() {
        assertEquals(
            "می خواهم وایفای را خاموش کن",
            PersianIntentEngine.canonicalize("میخوام وایفایو خاموشش کن")
        )
        assertEquals(
            "می شود بلوتوث را روشن کن",
            PersianIntentEngine.canonicalize("میشه بلوتوثو روشنش کن")
        )
        assertEquals(
            "برای من فایل منیجر را باز کن",
            PersianIntentEngine.canonicalize("برام فایل منیجرو باز کن")
        )
        assertEquals(
            "نمی خواهم اینترنت موبایل را قطع شه",
            PersianIntentEngine.canonicalize("نمیخوام اینترنت موبایلم قطع شه")
        )
    }

    @Test fun understandsPoliteQuestionShapedPersianCommandsAsActions() {
        listOf(
            "میشه وای فای رو خاموش کنی؟",
            "لطف می کنی بلوتوث رو روشن کنی؟",
            "چرا وای فای رو خاموش کن",
            "می تونی نور صفحه رو روی پنجاه درصد تنظیم کنی؟"
        ).forEach { phrase ->
            val result = PersianCommandUnderstanding.understand(phrase)
            assertEquals(phrase, PersianCommandUnderstanding.Kind.ACTION, result.kind)
        }
        assertEquals(
            PersianCommandUnderstanding.Operation.DISABLE,
            PersianCommandUnderstanding.understand("میشه وای فای رو خاموش کنی؟").operation
        )
        assertEquals(
            PersianCommandUnderstanding.Target.BLUETOOTH,
            PersianCommandUnderstanding.understand("لطف می کنی بلوتوث رو روشن کنی؟").target
        )
    }

    @Test fun doesNotTurnGenuineInformationQuestionsIntoActions() {
        listOf(
            "چرا وای فای خاموش می شود؟",
            "بلوتوث چطور کار می کند؟",
            "اینترنت موبایل چیست؟"
        ).forEach { phrase ->
            assertEquals(
                phrase,
                PersianCommandUnderstanding.Kind.QUESTION,
                PersianCommandUnderstanding.understand(phrase).kind
            )
        }
    }

    @Test fun recognizesColloquialTargetsAndKeepsInternetTypesDistinct() {
        assertEquals(
            PersianCommandUnderstanding.Target.MOBILE_DATA,
            PersianCommandUnderstanding.understand("نت گوشی رو روشن کن").target
        )
        assertEquals(
            PersianCommandUnderstanding.Target.FILES,
            PersianCommandUnderstanding.understand("فایل منیجر رو باز کن").target
        )
        assertEquals(
            PersianCommandUnderstanding.Target.CONTACTS,
            PersianCommandUnderstanding.understand("دفترچه تلفن رو باز کن").target
        )
        assertEquals(
            PersianCommandUnderstanding.Kind.AMBIGUOUS,
            PersianCommandUnderstanding.understand("اینترنت رو روشن کن").kind
        )
    }

    @Test fun preservesNegationAndDesiredStateMeaningAcrossColloquialSpeech() {
        assertEquals(
            PersianCommandUnderstanding.Operation.ENABLE,
            PersianCommandUnderstanding.understand("نمیخوام وای فای خاموش بشه").operation
        )
        assertEquals(
            PersianCommandUnderstanding.Kind.NEGATED,
            PersianCommandUnderstanding.understand("نمیخوام وای فای روشن بشه").kind
        )
        assertEquals(
            PersianCommandUnderstanding.Operation.DISABLE,
            PersianCommandUnderstanding.understand("وای فای روشن نباشه").operation
        )
    }


    @Test fun extractsUnquotedSmsBodyFromNaturalSpokenPersian() {
        assertEquals(
            "سلام خوبی",
            PersianCommandParameters.extractMessageBody("برو متن سلام خوبی رو برای علی ارسال کن")
        )
        assertEquals(
            "فردا ساعت پنج تماس بگیر",
            PersianCommandParameters.extractMessageBody("متن فردا ساعت پنج تماس بگیر رو برای مریم بفرست")
        )
        assertEquals(
            "سلام خوبی",
            PersianCommandParameters.extractMessageBody("متن «سلام خوبی» را برای علی ارسال کن")
        )
        assertEquals(null, PersianCommandParameters.extractMessageBody("برای علی پیامک بفرست"))
        assertEquals(null, PersianCommandParameters.extractMessageBody("متن سلام خوبی"))
    }

    @Test fun extractsRecipientWhenNaturalSmsCommandUsesTheSendVerb() {
        assertEquals(
            "علی",
            PersianCommandParameters.extract("برو متن سلام خوبی رو برای علی ارسال کن").recipient
        )
    }


    @Test fun understandsPositiveDesiredStateAndDoesNotInvertExplicitRefusal() {
        assertEquals(
            PersianCommandUnderstanding.Operation.ENABLE,
            PersianCommandUnderstanding.understand("میخوام وای فای روشن باشه").operation
        )
        assertEquals(
            PersianCommandUnderstanding.Operation.DISABLE,
            PersianCommandUnderstanding.understand("میخوام وای فای خاموش باشه").operation
        )
        assertEquals(
            PersianCommandUnderstanding.Kind.NEGATED,
            PersianCommandUnderstanding.understand("نمیخوام وای فای روشن باشه").kind
        )
        assertEquals(
            PersianCommandUnderstanding.Operation.ENABLE,
            PersianCommandUnderstanding.understand("نمیخوام وای فای خاموش باشه").operation
        )
    }

    @Test fun recognizesStandaloneMobileDataInColloquialSpeech() {
        assertEquals(
            PersianCommandUnderstanding.Target.MOBILE_DATA,
            PersianCommandUnderstanding.understand("دیتامو روشن کن").target
        )
    }


    @Test fun modelTranscriptResolverCanOnlyChooseAnExistingHighConfidenceHypothesis() {
        val choices = listOf("وای فای رو خاموش کن", "بلوتوث رو روشن کن")
        assertEquals(
            "بلوتوث رو روشن کن",
            LocalModelAssistant.chooseTranscriptFromModelOutput(
                """{"id":1,"confidence":0.93}""",
                choices
            )
        )
        assertEquals(
            null,
            LocalModelAssistant.chooseTranscriptFromModelOutput(
                """{"id":2,"confidence":0.99}""",
                choices
            )
        )
        assertEquals(
            null,
            LocalModelAssistant.chooseTranscriptFromModelOutput(
                """{"id":0,"confidence":0.4}""",
                choices
            )
        )
        assertEquals(
            null,
            LocalModelAssistant.chooseTranscriptFromModelOutput("متن نامعتبر", choices)
        )
    }

    @Test fun recognizesMoreNaturalPersianPoliteAndIndirectRequests() {
        val cases = listOf(
            "زحمت میکشی وای فای رو خاموش کنی" to PersianCommandUnderstanding.Operation.DISABLE,
            "لطف میکنی بلوتوث رو روشن کنی" to PersianCommandUnderstanding.Operation.ENABLE,
            "نور صفحه رو کمتر کن" to PersianCommandUnderstanding.Operation.DECREASE,
            "صدای گوشی رو بیشتر کن" to PersianCommandUnderstanding.Operation.INCREASE
        )
        cases.forEach { (phrase, expectedOperation) ->
            assertEquals(
                phrase,
                expectedOperation,
                PersianCommandUnderstanding.understand(phrase).operation
            )
        }
    }

    @Test fun doesNotInferAnActionFromProblemReportsOrUnclearReferences() {
        listOf(
            "صدای گوشی رو نمی شنوم",
            "اینترنت چرا کار نمی کنه",
            "همونو انجام بده"
        ).forEach { phrase ->
            val result = PersianCommandUnderstanding.understand(phrase)
            assertNotEquals(phrase, PersianCommandUnderstanding.Kind.ACTION, result.kind)
        }
    }


    @Test fun distinguishesNegativePersianStatusReportsFromRefusals() {
        assertEquals(
            PersianCommandUnderstanding.Kind.UNKNOWN,
            PersianCommandUnderstanding.understand("صدای گوشی رو نمی شنوم").kind
        )
        assertEquals(
            PersianCommandUnderstanding.Operation.DISABLE,
            PersianCommandUnderstanding.understand("نمیخوام اینترنت موبایل وصل باشه").operation
        )
        assertEquals(
            PersianCommandUnderstanding.Operation.ENABLE,
            PersianCommandUnderstanding.understand("نمیخوام وای فای قطع بشه").operation
        )
    }


    @Test fun consultsLocalPersianModelForUnknownAndAmbiguousSpeechOnly() {
        assertTrue(
            PersianCommandUnderstanding.shouldConsultLocalModel(PersianCommandUnderstanding.Kind.UNKNOWN)
        )
        assertTrue(
            PersianCommandUnderstanding.shouldConsultLocalModel(PersianCommandUnderstanding.Kind.AMBIGUOUS)
        )
        listOf(
            PersianCommandUnderstanding.Kind.ACTION,
            PersianCommandUnderstanding.Kind.QUESTION,
            PersianCommandUnderstanding.Kind.NEGATED,
            PersianCommandUnderstanding.Kind.SEARCH,
            PersianCommandUnderstanding.Kind.APP_LAUNCH
        ).forEach { kind ->
            assertFalse("Should not call semantic fallback for $kind",
                PersianCommandUnderstanding.shouldConsultLocalModel(kind))
        }
    }




    @Test fun onlyIdentifiesRecipientAndMessageComposerFieldsForConfirmedSmsAutomation() {
        assertTrue(
            AssistantAccessibilityService.isRecipientField(
                "com.example:id/recipient_input",
                null
            )
        )
        assertTrue(
            AssistantAccessibilityService.isRecipientField(
                null,
                "شماره گیرنده"
            )
        )
        assertFalse(
            AssistantAccessibilityService.isRecipientField(
                "com.example:id/message_body",
                "سلام"
            )
        )

        assertTrue(
            AssistantAccessibilityService.isMessageComposer(
                "com.example:id/message_input",
                null,
                null
            )
        )
        assertTrue(
            AssistantAccessibilityService.isMessageComposer(
                null,
                null,
                "متن پیام"
            )
        )
        assertFalse(
            AssistantAccessibilityService.isMessageComposer(
                "com.example:id/recipient_input",
                null,
                "گیرنده"
            )
        )
        assertFalse(
            AssistantAccessibilityService.isMessageComposer(
                "com.example:id/search_input",
                null,
                "جستجو"
            )
        )
    }

}
