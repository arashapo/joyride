package inc.`fun`.joyride

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PersianAssistantCoreTest {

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

    @Test fun extractsOnlyExplicitPostCallDtmfDigits() {
        val spokenCall = "با ۱۲۵ تماس بگیر و بعد از تماس اعداد ۱، ۲، ۵ را بزن"
        val callIntent = PersianCommandUnderstanding.understand(spokenCall)
        assertEquals(PersianCommandUnderstanding.Target.PHONE, callIntent.target)
        assertTrue(PersianCommandUnderstanding.isCompatibleAction(callIntent))
        assertEquals("125", PersianIntentEngine.extractPostCallDtmf(spokenCall))
        assertEquals("42", PersianIntentEngine.extractPostCallDtmf("زنگ بزن به ۱۲۵، سپس کد ۴۲ را وارد کن"))
        assertEquals(null, PersianIntentEngine.extractPostCallDtmf("با شماره ۱۲۵ تماس بگیر"))
        assertEquals(null, PersianIntentEngine.extractPostCallDtmf("بعد از تماس با علی صحبت کن"))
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
        assertEquals(null, AssistantCommandPlanner.createPlan("دوربین و بلوتوث را روشن کن"))
        assertEquals(null, AssistantCommandPlanner.createPlan("بلوتوث بعدش دوربین"))
    }

    

    

    

    

    

    @Test fun extractsSearchQueriesWithoutChangingIntentClassification() {
        val first = "جستجو درباره آب و هوا"
        val second = "جستجو درباره قیمت دلار"
        assertEquals(PersianCommandUnderstanding.Kind.SEARCH, PersianCommandUnderstanding.understand(first).kind)
        assertEquals(PersianCommandUnderstanding.Kind.SEARCH, PersianCommandUnderstanding.understand(second).kind)
        assertEquals("آب و هوا", PersianIntentEngine.extractSearchQuery(first))
        assertEquals("قیمت دلار", PersianIntentEngine.extractSearchQuery(second))
    }

    @Test fun keepsQuestionsAboutSearchAsQuestions() {
        assertEquals(
            PersianCommandUnderstanding.Kind.QUESTION,
            PersianCommandUnderstanding.understand("جستجو چیه؟").kind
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
        assertEquals("09123456789", PersianIntentEngine.normalizePhoneNumber("۰۹۱۲۳۴۵۶۷۸۹"))
        assertEquals("+14165550123", PersianIntentEngine.normalizePhoneNumber("+۱ ۴۱۶ ۵۵۵ ۰۱۲۳"))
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

    @Test fun extractsContactNamesForDirectCallAndSmsCommands() {
        assertEquals("علی", PersianIntentEngine.extractContactName("به علی زنگ بزن"))
        assertEquals("علی", PersianIntentEngine.extractContactName("با علی تماس بگیر"))
        assertEquals("علی", PersianIntentEngine.extractContactName("برای علی پیام بده"))
        assertEquals("علی", PersianIntentEngine.extractContactName("به علی پیام بده: سلام حالت چطوره"))
    }

    @Test fun preservesSmsBodyForVoiceConfirmedSending() {
        assertEquals(
            "سلام، حالت چطوره؟",
            PersianIntentEngine.extractExplicitMessageBody("به علی پیام بده: سلام، حالت چطوره؟")
        )
        assertEquals("", PersianIntentEngine.extractExplicitMessageBody("به علی پیام بده"))
    }

    @Test fun protectsExplicitCallAndSmsCommandsFromSubordinateText() {
        assertTrue(PersianCommandUnderstanding.isExplicitMessageCommand("به علی پیام بده: کمکم کن"))
        assertTrue(PersianCommandUnderstanding.isExplicitPhoneCommand("به علی زنگ بزن ببین جواب میده؟"))
        assertFalse(PersianCommandUnderstanding.isExplicitPhoneCommand("چطور به علی زنگ بزنم؟"))
        assertFalse(PersianCommandUnderstanding.isExplicitPhoneCommand("یادت باشه به علی زنگ بزن"))
        assertFalse(PersianCommandUnderstanding.isExplicitMessageCommand("یادت باشه به علی پیام بده"))
        assertFalse(PersianCommandUnderstanding.isExplicitMessageCommand("به علی زنگ بزن و پیام بده"))
        assertEquals(
            PersianCommandUnderstanding.Target.PHONE,
            PersianCommandUnderstanding.understand("به علی زنگ بزن و پیام بده").target
        )
    }

    @Test fun recognizesSpeakerphoneEnableAndDisableCommands() {
        val enable = PersianCommandUnderstanding.understand("بلندگو را روشن کن")
        val disable = PersianCommandUnderstanding.understand("بلندگو را خاموش کن")
        assertEquals(PersianCommandUnderstanding.Target.SPEAKERPHONE, enable.target)
        assertEquals(PersianCommandUnderstanding.Operation.ENABLE, enable.operation)
        assertTrue(PersianCommandUnderstanding.isCompatibleAction(enable))
        assertEquals(PersianCommandUnderstanding.Target.SPEAKERPHONE, disable.target)
        assertEquals(PersianCommandUnderstanding.Operation.DISABLE, disable.operation)
        assertTrue(PersianCommandUnderstanding.isCompatibleAction(disable))
    }

    @Test fun recognizesTheCoreHandsFreePhoneCommands() {
        val call = PersianCommandUnderstanding.understand("به علی زنگ بزن")
        assertEquals(PersianCommandUnderstanding.Target.PHONE, call.target)
        assertEquals(PersianCommandUnderstanding.Kind.ACTION, call.kind)
        assertEquals(
            PersianCommandUnderstanding.Kind.ACTION,
            PersianCommandUnderstanding.understand("به علی زنگ بزن ببین جواب میده؟").kind
        )
        assertEquals(
            PersianCommandUnderstanding.Kind.QUESTION,
            PersianCommandUnderstanding.understand("چطور به علی زنگ بزنم؟").kind
        )

        val sms = PersianCommandUnderstanding.understand("به علی پیام بده: سلام حالت چطوره؟")
        assertEquals(PersianCommandUnderstanding.Target.MESSAGES, sms.target)
        assertEquals(PersianCommandUnderstanding.Kind.ACTION, sms.kind)
        assertEquals(
            PersianCommandUnderstanding.Kind.QUESTION,
            PersianCommandUnderstanding.understand("چطور به علی پیام بده؟").kind
        )

        val read = PersianCommandUnderstanding.understand("متن رو بخون")
        assertEquals(PersianCommandUnderstanding.Target.READ_TEXT, read.target)

        val music = PersianCommandUnderstanding.understand("آهنگ بزار")
        assertEquals(PersianCommandUnderstanding.Target.MUSIC, music.target)
        assertEquals(PersianCommandUnderstanding.Operation.PLAY, music.operation)

        assertEquals("هوش مصنوعی", PersianIntentEngine.extractSearchQuery("در اینترنت درباره هوش مصنوعی بگرد"))
        assertEquals(
            PersianCommandUnderstanding.Kind.SEARCH,
            PersianCommandUnderstanding.understand("در اینترنت بگرد چرا آسمان آبی است").kind
        )
        assertEquals(
            PersianCommandUnderstanding.Kind.QUESTION,
            PersianCommandUnderstanding.understand("چرا باید جستجو کنم؟").kind
        )
    }

    @Test fun recognizesNaturalPhoneDialingAndScreenReadingAliases() {
        assertEquals(
            PersianCommandUnderstanding.Target.PHONE,
            PersianCommandUnderstanding.understand("شماره بگیر").target
        )
        assertEquals(
            PersianCommandUnderstanding.Target.READ_TEXT,
            PersianCommandUnderstanding.understand("متن این صفحه رو برام بخون").target
        )
    }

    @Test fun recognizesColloquialMusicPlaybackCommands() {
        val result = PersianCommandUnderstanding.understand("آهنگ بزار")
        assertEquals(PersianCommandUnderstanding.Kind.ACTION, result.kind)
        assertEquals(PersianCommandUnderstanding.Target.MUSIC, result.target)
        assertEquals(PersianCommandUnderstanding.Operation.PLAY, result.operation)
        assertTrue(PersianCommandUnderstanding.isCompatibleAction(result))
    }

    @Test fun recognizesReadCurrentScreenTextCommand() {
        val result = PersianCommandUnderstanding.understand("متن رو بخون")
        assertEquals(PersianCommandUnderstanding.Kind.ACTION, result.kind)
        assertEquals(PersianCommandUnderstanding.Target.READ_TEXT, result.target)
        assertTrue(PersianCommandUnderstanding.isCompatibleAction(result))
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

    


    @Test fun asksWhichInternetConnectionTheUserMeans() {
        assertEquals(
            PersianCommandUnderstanding.Kind.AMBIGUOUS,
            PersianCommandUnderstanding.understand("دیتای گوشی رو خاموش کن").kind
        )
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
            assertTrue(phrase, PersianCommandUnderstanding.isCompatibleAction(result))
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
        assertTrue(help.contains("یه آهنگ پخش کن"))
        assertFalse(help.contains("وایفای رو وصل کن"))
        assertFalse(help.contains("بلوتوثو خاموش کن"))
        assertFalse(help.contains("تماس رو روی بلندگو بذار"))
        assertTrue(help.contains("پخش موسیقی از آهنگ‌های ذخیره‌شده"))
        assertTrue(help.contains("خواندن متن صفحه"))
        assertTrue(help.contains("دسترسی کنترل تنظیمات"))
    }

    @Test fun extractsExplicitContactNamesFromPersianCallAndMessageCommands() {
        val call = PersianCommandUnderstanding.understand("به علی زنگ بزن")
        assertEquals(PersianCommandUnderstanding.Kind.ACTION, call.kind)
        assertEquals(PersianCommandUnderstanding.Target.PHONE, call.target)
        assertEquals("علی", PersianIntentEngine.extractContactName("به علی زنگ بزن"))
        assertEquals(
            PersianCommandUnderstanding.Target.PHONE,
            PersianCommandUnderstanding.understand("به علی زنگ بزنم").target
        )
        assertEquals("علی", PersianIntentEngine.extractContactName("به علی زنگ بزنم"))
        assertEquals("علی", PersianIntentEngine.extractContactName("به علی زنگ بزنید"))
        assertEquals("علی", PersianIntentEngine.extractContactName("به علی تماس بگیرم"))
        assertEquals("علی", PersianIntentEngine.extractContactName("زنگ بزنم به علی"))
        assertEquals("مریم رضایی", PersianIntentEngine.extractContactName("با مریم رضایی تماس بگیر"))
        assertEquals("علی", PersianIntentEngine.extractContactName("به علی یه پیام بده"))
        assertEquals("علی", PersianIntentEngine.extractContactName("به دکتر علی زنگ بزن"))
        assertEquals("علی", PersianIntentEngine.extractContactName("به علی پیام بده با متن ممنون"))
        assertEquals(
            PersianCommandUnderstanding.Target.MESSAGES,
            PersianCommandUnderstanding.understand("به علی پیام بفرست ممنون").target
        )
        assertEquals(
            PersianCommandUnderstanding.Target.MESSAGES,
            PersianCommandUnderstanding.understand("به علی پیام بفرستم سلام").target
        )
        assertEquals("علی", PersianIntentEngine.extractContactName("به علی پیام بفرست ممنون"))
        assertEquals("علی", PersianIntentEngine.extractContactName("به علی پیامک بفرست ممنون"))
        assertEquals("ممنون", PersianIntentEngine.extractExplicitMessageBody("به علی پیام بفرست ممنون"))
        assertEquals("ممنون", PersianIntentEngine.extractExplicitMessageBody("به علی پیامک بفرست ممنون"))
        assertEquals("سلام", PersianIntentEngine.extractExplicitMessageBody("به علی پیام بفرستم: سلام"))
        assertEquals("سلام", PersianIntentEngine.extractExplicitMessageBody("به علی پیام بدهم با متن: سلام"))
        assertEquals("سلام", PersianIntentEngine.extractExplicitMessageBody("به علی پیامک بفرستید: سلام"))
        assertEquals("رضا", PersianIntentEngine.extractContactName("پیامک بده به رضا"))
        assertEquals(null, PersianIntentEngine.extractContactName("با شماره ۱۲۵ تماس بگیر"))
        assertEquals(null, PersianIntentEngine.extractContactName("تماس بگیر"))
        assertTrue(PersianIntentEngine.contactNameMatches("علی رضایی", "علی"))
        assertTrue(PersianIntentEngine.contactNameMatches("مریم رضایی", "مریم رضایی"))
        assertFalse(PersianIntentEngine.contactNameMatches("محمدعلی رضایی", "علی"))
        assertFalse(PersianIntentEngine.contactNameMatches("علی رضایی", "رضا"))
        assertFalse(PersianIntentEngine.contactNameMatches("علی", ""))
    }

    @Test fun extractsOnlyExplicitPersianMapDestinations() {
        assertEquals(
            PersianCommandUnderstanding.Target.MAPS,
            PersianCommandUnderstanding.understand("مسیر به تهران").target
        )
        assertEquals("تهران", PersianIntentEngine.extractMapDestination("مسیر به تهران رو نشون بده"))
        assertEquals("فرودگاه", PersianIntentEngine.extractMapDestination("مسیر از خانه تا فرودگاه"))
        assertEquals("شیراز", PersianIntentEngine.extractMapDestination("نقشه شیراز رو باز کن"))
        assertEquals("", PersianIntentEngine.extractMapDestination("نقشه رو باز کن"))
    }

    @Test fun recognizesFormalAndColloquialPersianDateTimeQuestions() {
        listOf(
            "امروز چندمه؟", "چندمه امروز؟", "امروز چندم ماهه",
            "امروز تاریخ چنده", "تاریخ امروز چیه", "تاریخ شمسی امروز",
            "امروز چه تاریخی داریم", "امروز چه روزیه", "امروز چندشنبه است"
        ).forEach { assertTrue(it, PersianDateTimeIntent.isDateQuestion(it)) }
        listOf(
            "ساعت چنده؟", "الان ساعت چند", "الان ساعت چند هست",
            "الان چه ساعتیه", "ساعت الان", "وقت چنده",
            "چه ساعتی شده", "ساعت فعلی", "ساعت رو بگو"
        ).forEach { assertTrue(it, PersianDateTimeIntent.isTimeQuestion(it)) }
        assertFalse(PersianDateTimeIntent.isDateQuestion("برای ساعت هفت آلارم بذار"))
        assertFalse(PersianDateTimeIntent.isTimeQuestion("ساعت گوشی رو تنظیم کن"))
    }

    @Test fun parsesSpokenPersianAlarmTimes() {
        assertEquals(7 to 0, PersianCommandParameters.parseAlarmTime("برای ساعت هفت صبح آلارم بذار"))
        assertEquals(19 to 30, PersianCommandParameters.parseAlarmTime("آلارم ساعت ۱۹:۳۰ تنظیم کن"))
        assertEquals(7 to 30, PersianCommandParameters.parseAlarmTime("ساعت ۷:۳۰ صبح آلارم بذار"))
        assertEquals(7 to 30, PersianCommandParameters.parseAlarmTime("برای ساعت هفت و نیم صبح آلارم بذار"))
        assertEquals(7 to 15, PersianCommandParameters.parseAlarmTime("برای ساعت هفت و ربع صبح آلارم بذار"))
        assertEquals(7 to 45, PersianCommandParameters.parseAlarmTime("برای ساعت هفت و سه ربع صبح آلارم بذار"))
        assertEquals(7 to 20, PersianCommandParameters.parseAlarmTime("برای ساعت هفت و بیست صبح آلارم بذار"))
        assertEquals(7 to 25, PersianCommandParameters.parseAlarmTime("برای ساعت هفت و بیست و پنج صبح آلارم بذار"))
        assertEquals(23 to 0, PersianCommandParameters.parseAlarmTime("برای ساعت بیست و سه آلارم بذار"))
        assertEquals(21 to 15, PersianCommandParameters.parseAlarmTime("ساعت بیست و یک:۱۵"))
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
        assertEquals(1500, PersianCommandParameters.parseTimerSeconds("بیست و پنج دقیقه"))
        assertEquals(1500, PersianCommandParameters.parseTimerSeconds("تایمر بیست و پنج دقیقه"))
        assertEquals(4500, PersianCommandParameters.parseTimerSeconds("هفتاد و پنج دقیقه"))
        assertEquals(5400, PersianCommandParameters.parseTimerSeconds("نود دقیقه"))
        assertEquals(330, PersianCommandParameters.parseTimerSeconds("پنج دقیقه و نیم"))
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
            Triple(PersianCommandUnderstanding.Target.HOTSPOT, PersianCommandUnderstanding.Operation.ENABLE, "نقطه اتصال")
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
        assertTrue(PersianCommandUnderstanding.isCompatibleAction(speaker))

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
            assertFalse(backup.exists())
            assertFalse(temporary.exists())
        } finally {
            directory.deleteRecursively()
        }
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



    @Test fun parsesPersianAlarmTimesWithoutGuessingInvalidValues() {
        assertEquals(7 to 30, PersianCommandParameters.parseAlarmTime("آلارم ساعت ۷:۳۰ صبح"))
        assertEquals(19 to 15, PersianCommandParameters.parseAlarmTime("ساعت ۱۹:۱۵"))
        assertEquals(12 to 0, PersianCommandParameters.parseAlarmTime("ساعت دوازده"))
        assertEquals(null, PersianCommandParameters.parseAlarmTime("آلارم ساعت ۲۵:۷۰"))
        assertEquals(null, PersianCommandParameters.parseAlarmTime("برای بعداً آلارم بذار"))
    }

    @Test fun detectsExplicitMultiStepSequencesEvenWhenThePlanIsRejected() {
        assertTrue(AssistantCommandPlanner.hasExplicitSequence("وای فای رو روشن کن و بعد کار نامشخصی انجام بده"))
        assertTrue(AssistantCommandPlanner.hasExplicitSequence("باز کن دوربین و سپس به علی زنگ بزن"))
        assertTrue(AssistantCommandPlanner.hasExplicitSequence("باز کن دوربین بعد از اون تقویم رو باز کن"))
        assertTrue(!AssistantCommandPlanner.hasExplicitSequence("بعد از تماس با علی صحبت کن"))
        assertTrue(!AssistantCommandPlanner.hasExplicitSequence("با ۱۲۵ تماس بگیر و بعد از تماس اعداد ۱، ۲، ۵ را بزن"))
        assertTrue(!AssistantCommandPlanner.hasExplicitSequence("با ۱۲۵ تماس بگیر و بعدش کد ۱۲ را وارد کن"))
        assertEquals("12", PersianIntentEngine.extractPostCallDtmf("با ۱۲۵ تماس بگیر و بعدش کد ۱۲ را وارد کن"))
        assertEquals(null, AssistantCommandPlanner.createPlan("با ۱۲۵ تماس بگیر و بعد از تماس اعداد ۱، ۲، ۵ را بزن"))
        assertTrue(AssistantCommandPlanner.hasExplicitSequence("وای فای رو روشن کن و بعدش کد ۱۲ را وارد کن"))
        assertTrue(!AssistantCommandPlanner.hasExplicitSequence("وای فای رو روشن کن"))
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

        val fourSteps = AssistantCommandPlanner.createPlan(
            "دوربین رو باز کن و بعد نقشه رو باز کن و سپس تقویم رو باز کن و بعد مخاطبین رو باز کن"
        )
        assertEquals(
            listOf("دوربین رو باز کن", "نقشه رو باز کن", "تقویم رو باز کن", "مخاطبین رو باز کن"),
            fourSteps
        )

        val twentySteps = AssistantCommandPlanner.createPlan(
            List(20) { "دوربین رو باز کن" }.joinToString(" و بعد ")
        )
        assertEquals(20, twentySteps?.size)

        val reminderPlan = AssistantCommandPlanner.createPlan(
            "دوربین رو باز کن و بعدش فردا ساعت ۹ صبح یادم بنداز با علی تماس بگیر"
        )
        assertEquals(
            listOf("دوربین رو باز کن", "فردا ساعت ۹ صبح یادم بنداز با علی تماس بگیر"),
            reminderPlan
        )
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
                List(21) { "دوربین رو باز کن" }.joinToString(" و بعد ")
            ) == null
        )
        assertTrue(AssistantCommandPlanner.createPlan("وای فای رو روشن کن") == null)
        assertEquals(null, AssistantCommandPlanner.createPlan("باز کن دوربین و بعد به علی زنگ بزن"))
        assertEquals(null, AssistantCommandPlanner.createPlan("باز کن دوربین و بعد به علی پیامک بده"))
        assertEquals(null, AssistantCommandPlanner.createPlan("باز کن دوربین و سپس شماره بگیر برای ۱۲۳"))
        assertEquals(null, AssistantCommandPlanner.createPlan("باز کن دوربین و بعدش اس ام اس بفرست به علی"))
        assertEquals(
            null,
            AssistantCommandPlanner.createPlan("دوربین رو باز کن و بعد یادآوری جلسه فردا رو لغو کن")
        )
    }

    @Test fun recognizesExpandedAndroidSettingsNavigationCommands() {
        val cases = listOf(
            "اعلان‌های گوشی رو باز کن" to PersianCommandUnderstanding.Target.NOTIFICATIONS,
            "تنظیمات صفحه نمایش رو باز کن" to PersianCommandUnderstanding.Target.DISPLAY,
            "تنظیمات صدا رو باز کن" to PersianCommandUnderstanding.Target.SOUND,
            "فضای ذخیره سازی گوشی رو باز کن" to PersianCommandUnderstanding.Target.STORAGE,
            "تنظیمات امنیت گوشی رو باز کن" to PersianCommandUnderstanding.Target.SECURITY,
            "مدیریت حساب‌ها رو باز کن" to PersianCommandUnderstanding.Target.ACCOUNTS,
            "مصرف اینترنت رو نشون بده" to PersianCommandUnderstanding.Target.DATA_USAGE
        )
        cases.forEach { (phrase, expectedTarget) ->
            val result = PersianCommandUnderstanding.understand(phrase)
            assertEquals("phrase=$phrase", PersianCommandUnderstanding.Kind.ACTION, result.kind)
            assertEquals("phrase=$phrase", expectedTarget, result.target)
            assertEquals("phrase=$phrase", PersianCommandUnderstanding.Operation.OPEN, result.operation)
            assertTrue("phrase=$phrase", PersianCommandUnderstanding.isCompatibleAction(result))
        }
    }

    @Test fun specificSettingsPanelWinsOverGenericSettingsOrVolumeWords() {
        assertEquals(
            PersianCommandUnderstanding.Target.BLUETOOTH,
            PersianCommandUnderstanding.understand("تنظیمات بلوتوث رو باز کن").target
        )
        assertEquals(
            PersianCommandUnderstanding.Target.SOUND,
            PersianCommandUnderstanding.understand("تنظیمات صدا رو باز کن").target
        )
    }

    @Test fun rejectsUnsupportedOperationsForNewSettingsTargets() {
        val targets = listOf(
            PersianCommandUnderstanding.Target.NOTIFICATIONS,
            PersianCommandUnderstanding.Target.DISPLAY,
            PersianCommandUnderstanding.Target.SOUND,
            PersianCommandUnderstanding.Target.STORAGE,
            PersianCommandUnderstanding.Target.SECURITY,
            PersianCommandUnderstanding.Target.ACCOUNTS,
            PersianCommandUnderstanding.Target.DATA_USAGE
        )
        targets.forEach { target ->
            assertFalse(
                PersianCommandUnderstanding.isCompatibleAction(
                    PersianCommandUnderstanding.Result(
                        PersianCommandUnderstanding.Kind.ACTION,
                        target,
                        PersianCommandUnderstanding.Operation.DISABLE
                    )
                )
            )
        }
    }

    @Test fun parsesExplicitPersianVolumePercentagesSafely() {
        assertEquals(50, PersianCommandParameters.parsePercentage("صدا را روی ۵۰ درصد بگذار"))
        assertEquals(50, PersianCommandParameters.parsePercentage("صدا را روی پنجاه درصد بگذار"))
        assertEquals(0, PersianCommandParameters.parsePercentage("صدا را روی ۰ درصد بگذار"))
        assertEquals(100, PersianCommandParameters.parsePercentage("صدا را روی 100% بگذار"))
        assertEquals(null, PersianCommandParameters.parsePercentage("صدا را روی ۱۵۰ درصد بگذار"))
        assertEquals(null, PersianCommandParameters.parsePercentage("صدا را بیشتر کن"))
    }

    @Test fun recognizesExplicitVolumeLevelAsASupportedAction() {
        val result = PersianCommandUnderstanding.understand("صدا رو روی ۵۰ درصد بذار")
        assertEquals(PersianCommandUnderstanding.Kind.ACTION, result.kind)
        assertEquals(PersianCommandUnderstanding.Target.VOLUME, result.target)
        assertEquals(PersianCommandUnderstanding.Operation.SET, result.operation)
        assertTrue(PersianCommandUnderstanding.isCompatibleAction(result))
    }
    @Test fun recognizesMusicPlaybackTransportCommands() {
        val cases = listOf(
            "موسیقی رو متوقف کن" to PersianCommandUnderstanding.Operation.PAUSE,
            "آهنگ بعدی" to PersianCommandUnderstanding.Operation.NEXT,
            "آهنگ قبلی" to PersianCommandUnderstanding.Operation.PREVIOUS,
            "موسیقی رو ادامه بده" to PersianCommandUnderstanding.Operation.PLAY
        )
        cases.forEach { (phrase, operation) ->
            val result = PersianCommandUnderstanding.understand(phrase)
            assertEquals("phrase=$phrase", PersianCommandUnderstanding.Kind.ACTION, result.kind)
            assertEquals("phrase=$phrase", PersianCommandUnderstanding.Target.MUSIC, result.target)
            assertEquals("phrase=$phrase", operation, result.operation)
            assertTrue("phrase=$phrase", PersianCommandUnderstanding.isCompatibleAction(result))
        }
    }


    @Test fun parsesPersianCalendarEventTitleDateAndTime() {
        val numeric = PersianCommandParameters.parseCalendarEvent(
            "فردا ساعت ۱۵ جلسه با علی رو تو تقویم ثبت کن"
        )
        assertEquals("جلسه با علی", numeric?.title)
        assertEquals(1, numeric?.dayOffset)
        assertEquals(15 to 0, numeric?.time)

        val spoken = PersianCommandParameters.parseCalendarEvent(
            "پس فردا ساعت سه عصر برای جلسه کاری رویداد ثبت کن"
        )
        assertEquals("جلسه کاری", spoken?.title)
        assertEquals(2, spoken?.dayOffset)
        assertEquals(3 to 0, spoken?.time)
    }

    @Test fun recognizesCalendarEventCreationSeparatelyFromOpeningCalendar() {
        val create = PersianCommandUnderstanding.understand(
            "فردا ساعت ۱۵ جلسه با علی رو تو تقویم ثبت کن"
        )
        assertEquals(PersianCommandUnderstanding.Kind.ACTION, create.kind)
        assertEquals(PersianCommandUnderstanding.Target.CALENDAR, create.target)
        assertEquals(PersianCommandUnderstanding.Operation.SET, create.operation)
        assertTrue(PersianCommandUnderstanding.isCompatibleAction(create))

        val open = PersianCommandUnderstanding.understand("تقویم رو باز کن")
        assertEquals(PersianCommandUnderstanding.Target.CALENDAR, open.target)
        assertEquals(PersianCommandUnderstanding.Operation.OPEN, open.operation)
    }


    @Test fun recognizesAndParsesPersianReminders() {
        val command = "فردا ساعت ۹ صبح یادم بنداز با علی تماس بگیر"
        val understood = PersianCommandUnderstanding.understand(command)
        assertEquals(PersianCommandUnderstanding.Kind.ACTION, understood.kind)
        assertEquals(PersianCommandUnderstanding.Target.REMINDER, understood.target)
        assertEquals(PersianCommandUnderstanding.Operation.SET, understood.operation)
        assertTrue(PersianCommandUnderstanding.isCompatibleAction(understood))
        assertTrue(!PersianCommandUnderstanding.isExplicitPhoneCommand(command))
        assertTrue(!PersianCommandUnderstanding.isExplicitMessageCommand(command))

        val details = PersianCommandParameters.parseCalendarEvent(command)
        assertEquals("با علی تماس بگیر", details?.title)
        assertEquals(1, details?.dayOffset)
        assertEquals(9 to 0, details?.time)
    }


    @Test fun recognizesOnDemandNotificationReadingSeparatelyFromSettings() {
        val read = PersianCommandUnderstanding.understand("اعلان های گوشی رو بخون")
        assertEquals(PersianCommandUnderstanding.Kind.ACTION, read.kind)
        assertEquals(PersianCommandUnderstanding.Target.NOTIFICATIONS, read.target)
        assertEquals(PersianCommandUnderstanding.Operation.READ, read.operation)
        assertTrue(PersianCommandUnderstanding.isCompatibleAction(read))

        val settings = PersianCommandUnderstanding.understand("اعلان های گوشی رو باز کن")
        assertEquals(PersianCommandUnderstanding.Target.NOTIFICATIONS, settings.target)
        assertEquals(PersianCommandUnderstanding.Operation.OPEN, settings.operation)
    }


    @Test fun directCallsRequireAnExplicitConfirmationPolicy() {
        listOf("به علی زنگ بزن", "با شماره ۱۲۳۴۵۶۷۸۹ تماس بگیر").forEach { command ->
            val result = PersianCommandUnderstanding.understand(command)
            assertEquals(PersianCommandUnderstanding.Kind.ACTION, result.kind)
            assertEquals(PersianCommandUnderstanding.Target.PHONE, result.target)
            assertTrue(PersianCommandUnderstanding.requiresExplicitConfirmation(result))
        }

        val settings = PersianCommandUnderstanding.understand("بلوتوث رو روشن کن")
        assertFalse(PersianCommandUnderstanding.requiresExplicitConfirmation(settings))
    }


    @Test fun conversationMemoryExcludesDirectCommunicationDetails() {
        assertFalse(ConversationPrivacyPolicy.shouldStore("user", "به علی زنگ بزن"))
        assertFalse(ConversationPrivacyPolicy.shouldStore("user", "به علی پیام بده: شماره حساب من ..."))
        assertFalse(ConversationPrivacyPolicy.shouldStore("assistant", "این پیامک ارسال شود؟ متن: سلام علی"))
        assertFalse(ConversationPrivacyPolicy.shouldStore("assistant", "درخواست تماس با علی ثبت شد"))
        assertFalse(ConversationPrivacyPolicy.shouldStore("user", "به ali@example.com ایمیل بزن موضوع سلام متن اطلاعات خصوصی"))
        assertTrue(ConversationPrivacyPolicy.shouldStore("user", "تفاوت وای فای و بلوتوث چیه؟"))
        assertTrue(ConversationPrivacyPolicy.shouldStore("user", "فردا ساعت ۹ یادم بنداز جلسه دارم"))
    }

    @Test fun recognizesRemainingSettingsAndManagementTargets() {
        val cases = listOf(
            "تنظیمات باتری رو باز کن" to PersianCommandUnderstanding.Target.BATTERY,
            "زبان گوشی رو باز کن" to PersianCommandUnderstanding.Target.LANGUAGE,
            "تنظیمات تاریخ رو باز کن" to PersianCommandUnderstanding.Target.DATE_TIME,
            "تنظیمات دسترسی پذیری رو باز کن" to PersianCommandUnderstanding.Target.ACCESSIBILITY,
            "مدیریت برنامه ها رو باز کن" to PersianCommandUnderstanding.Target.APPS,
            "تنظیمات حریم خصوصی رو باز کن" to PersianCommandUnderstanding.Target.PRIVACY
        )
        cases.forEach { (command, expectedTarget) ->
            val result = PersianCommandUnderstanding.understand(command)
            assertEquals(command, PersianCommandUnderstanding.Kind.ACTION, result.kind)
            assertEquals(command, expectedTarget, result.target)
            assertEquals(command, PersianCommandUnderstanding.Operation.OPEN, result.operation)
            assertTrue(command, PersianCommandUnderstanding.isCompatibleAction(result))
        }
    }

    @Test fun recognizesExplicitContactNumberLookupRequests() {
        val first = PersianCommandUnderstanding.understand("شماره علی چنده؟")
        assertEquals(PersianCommandUnderstanding.Kind.ACTION, first.kind)
        assertEquals(PersianCommandUnderstanding.Target.CONTACTS, first.target)
        assertEquals(PersianCommandUnderstanding.Operation.READ, first.operation)
        assertTrue(PersianCommandUnderstanding.isCompatibleAction(first))
        assertEquals("علی", PersianIntentEngine.extractContactLookupName("شماره علی چنده؟"))

        val second = PersianCommandUnderstanding.understand("شماره تلفن خانم مریم رو بگو")
        assertEquals(PersianCommandUnderstanding.Target.CONTACTS, second.target)
        assertEquals(PersianCommandUnderstanding.Operation.READ, second.operation)
        assertEquals("مریم", PersianIntentEngine.extractContactLookupName("شماره تلفن خانم مریم رو بگو"))
    }

    @Test fun recognizesWhatsAppAndTelegramMessageDraftRequests() {
        val commands = listOf(
            "در واتساپ پیام بده متن سلام" to "سلام",
            "در تلگرام پیام بده متن وقت بخیر" to "وقت بخیر"
        )
        commands.forEach { (command, expectedBody) ->
            val result = PersianCommandUnderstanding.understand(command)
            assertEquals(PersianCommandUnderstanding.Kind.ACTION, result.kind)
            assertEquals(PersianCommandUnderstanding.Target.MESSAGES, result.target)
            assertTrue(PersianCommandUnderstanding.isExplicitMessageCommand(command))
            assertEquals(expectedBody, PersianIntentEngine.extractExplicitMessageBody(command))
            assertFalse(ConversationPrivacyPolicy.shouldStore("user", command))
        }
    }

    @Test fun credentialsAndFinancialSecretsNeverEnterConversationMemory() {
        assertFalse(ConversationPrivacyPolicy.shouldStore("user", "رمز عبور من 123456 است"))
        assertFalse(ConversationPrivacyPolicy.shouldStore("user", "شماره کارت من را یادت باشه"))
        assertFalse(ConversationPrivacyPolicy.shouldStore("assistant", "رمز یکبار مصرف شما دریافت شد"))
        assertTrue(ConversationPrivacyPolicy.shouldStore("user", "ترجیح می‌دهم پاسخ‌ها کوتاه باشند"))
    }

    @Test fun rawPhoneNumbersAndEmailAddressesNeverEnterUserMemory() {
        assertFalse(ConversationPrivacyPolicy.shouldStore("user", "شماره من ۰۹۱۲۳۴۵۶۷۸۹ است"))
        assertFalse(ConversationPrivacyPolicy.shouldStore("user", "ایمیل من ali@example.com است"))
        assertTrue(ConversationPrivacyPolicy.shouldStore("user", "امروز جلسه دارم"))
    }

    @Test fun assistantContactDetailsNeverEnterConversationMemory() {
        assertFalse(ConversationPrivacyPolicy.shouldStore("assistant", "شماره ثبت‌شده برای علی این است: 09123456789"))
        assertFalse(ConversationPrivacyPolicy.shouldStore("assistant", "نشانی ایمیل ثبت‌شده: ali@example.com"))
        assertTrue(ConversationPrivacyPolicy.shouldStore("assistant", "بلوتوث روشن شد."))
    }

    @Test fun contactLookupDetailsAreExcludedFromConversationMemory() {
        assertFalse(ConversationPrivacyPolicy.shouldStore("user", "شماره علی چنده؟"))
        assertFalse(ConversationPrivacyPolicy.shouldStore("user", "شماره تلفن مریم رو بگو"))
        assertTrue(ConversationPrivacyPolicy.shouldStore("user", "مخاطبین رو باز کن"))
    }

    @Test fun recognizesEmailDraftRequestsWithoutSendingAutomatically() {
        val result = PersianCommandUnderstanding.understand("به ali@example.com ایمیل بزن")
        assertEquals(PersianCommandUnderstanding.Kind.ACTION, result.kind)
        assertEquals(PersianCommandUnderstanding.Target.EMAIL, result.target)
        assertEquals(PersianCommandUnderstanding.Operation.OPEN, result.operation)
        assertTrue(PersianCommandUnderstanding.isCompatibleAction(result))

        val inbox = PersianCommandUnderstanding.understand("ایمیل رو باز کن")
        assertEquals(PersianCommandUnderstanding.Kind.ACTION, inbox.kind)
        assertEquals(PersianCommandUnderstanding.Target.EMAIL, inbox.target)
        assertEquals(PersianCommandUnderstanding.Operation.OPEN, inbox.operation)
        assertTrue(PersianCommandUnderstanding.isCompatibleAction(inbox))
    }



    @Test fun distinguishesRequestedOffStateFromProhibitedAction() {
        val spokenOff = PersianCommandUnderstanding.understand("بلوتوث روشن نباشه")
        assertEquals(PersianCommandUnderstanding.Kind.ACTION, spokenOff.kind)
        assertEquals(PersianCommandUnderstanding.Target.BLUETOOTH, spokenOff.target)
        assertEquals(PersianCommandUnderstanding.Operation.DISABLE, spokenOff.operation)

        val preferenceOff = PersianCommandUnderstanding.understand("نمیخوام وای فای روشن باشه")
        assertEquals(PersianCommandUnderstanding.Kind.ACTION, preferenceOff.kind)
        assertEquals(PersianCommandUnderstanding.Target.WIFI, preferenceOff.target)
        assertEquals(PersianCommandUnderstanding.Operation.DISABLE, preferenceOff.operation)

        val keepOff = PersianCommandUnderstanding.understand("هات اسپات خاموش باشه")
        assertEquals(PersianCommandUnderstanding.Kind.ACTION, keepOff.kind)
        assertEquals(PersianCommandUnderstanding.Operation.DISABLE, keepOff.operation)

        assertEquals(
            PersianCommandUnderstanding.Kind.NEGATED,
            PersianCommandUnderstanding.understand("بلوتوث رو روشن نکن").kind
        )
        assertEquals(
            PersianCommandUnderstanding.Kind.NEGATED,
            PersianCommandUnderstanding.understand("نمیخوام بلوتوث رو روشن کنی").kind
        )
    }


    @Test fun keepsOneShotSessionAliveForPendingConfirmationsAndPlans() {
        assertFalse(
            AssistantSessionPolicy.shouldFinishStandaloneSession(
                hasVisibleBubble = false,
                continuousListening = false,
                serviceDestroyed = false,
                hasPendingInteraction = true
            )
        )
        assertTrue(
            AssistantSessionPolicy.shouldFinishStandaloneSession(
                hasVisibleBubble = false,
                continuousListening = false,
                serviceDestroyed = false,
                hasPendingInteraction = false
            )
        )
        assertFalse(
            AssistantSessionPolicy.shouldFinishStandaloneSession(
                hasVisibleBubble = true,
                continuousListening = false,
                serviceDestroyed = false,
                hasPendingInteraction = false
            )
        )
        assertFalse(
            AssistantSessionPolicy.shouldFinishStandaloneSession(
                hasVisibleBubble = false,
                continuousListening = true,
                serviceDestroyed = false,
                hasPendingInteraction = false
            )
        )
        assertFalse(
            AssistantSessionPolicy.shouldFinishStandaloneSession(
                hasVisibleBubble = false,
                continuousListening = false,
                serviceDestroyed = true,
                hasPendingInteraction = false
            )
        )
    }


    @Test fun filtersLegacySensitiveConversationTurnsBeforeModelContext() {
        val safe = ConversationPrivacyPolicy.filterSafeTurns(
            listOf(
                "user" to "سلام",
                "user" to "به علی زنگ بزن",
                "user" to "یه تماس به علی بزن",
                "user" to "یه پیام برای علی بفرست",
                "user" to "رمز عبور من 123456 است",
                "assistant" to "شماره ثبت شده برای علی 09123456789 است",
                "assistant" to "مخاطبی با نام علی پیدا نشد",
                "assistant" to "برای علی چند شماره پیدا شد",
                "assistant" to "این پیامک ارسال شود؟ متن: سلام علی"
            )
        )
        assertEquals(listOf("user" to "سلام"), safe)
    }


    @Test fun filtersLegacySensitiveSavedPreferences() {
        assertEquals(
            listOf("ترجیح می‌دهم پاسخ‌ها کوتاه باشند"),
            ConversationPrivacyPolicy.filterSafePreferences(
                listOf(
                    "ترجیح می‌دهم پاسخ‌ها کوتاه باشند",
                    "رمز عبور من 123456 است",
                    "شماره کارت 1234567890123456"
                )
            )
        )
    }


    @Test fun distinguishesDisallowedEnabledStateFromNegatedAction() {
        listOf(
            "نمیخوام بلوتوث روشن بشه",
            "نمیخوام وای فای فعال بشه",
            "نمی‌خوام هات اسپات وصل بشه"
        ).forEach { phrase ->
            assertEquals(
                phrase,
                PersianCommandUnderstanding.Kind.NEGATED,
                PersianCommandUnderstanding.understand(phrase).kind
            )
        }
        val unwantedEnabledState = PersianCommandUnderstanding.understand("نمیخوام موقعیت مکانی روشن باشه")
        assertEquals(PersianCommandUnderstanding.Kind.ACTION, unwantedEnabledState.kind)
        assertEquals(PersianCommandUnderstanding.Operation.DISABLE, unwantedEnabledState.operation)
        val batteryOff = PersianCommandUnderstanding.understand("نمیخوام ذخیره انرژی روشن باشه")
        assertEquals(PersianCommandUnderstanding.Kind.ACTION, batteryOff.kind)
        assertEquals(PersianCommandUnderstanding.Target.BATTERY, batteryOff.target)
        assertEquals(PersianCommandUnderstanding.Operation.DISABLE, batteryOff.operation)

        val speakerOff = PersianCommandUnderstanding.understand("بلندگو روشن نباشه")
        assertEquals(PersianCommandUnderstanding.Kind.ACTION, speakerOff.kind)
        assertEquals(PersianCommandUnderstanding.Target.SPEAKERPHONE, speakerOff.target)
        assertEquals(PersianCommandUnderstanding.Operation.DISABLE, speakerOff.operation)

        listOf(
            "بلوتوث رو روشن نکن",
            "وای فای رو فعال نکن",
            "هات اسپات رو وصل نکن"
        ).forEach { phrase ->
            assertEquals(phrase, PersianCommandUnderstanding.Kind.NEGATED,
                PersianCommandUnderstanding.understand(phrase).kind)
        }
    }


    @Test fun parsesReminderListAndCancellationCommands() {
        assertEquals(ReminderCommandParser.Action.LIST,
            ReminderCommandParser.parse("یادآوری‌های من رو بخون").action)
        assertEquals(ReminderCommandParser.Action.CANCEL_MATCHING,
            ReminderCommandParser.parse("یادآوری جلسه فردا رو لغو کن").action)
        assertEquals("جلسه فردا",
            ReminderCommandParser.parse("یادآوری جلسه فردا رو لغو کن").titleQuery)
        assertEquals(ReminderCommandParser.Action.CANCEL_ALL,
            ReminderCommandParser.parse("همه یادآوری‌ها رو لغو کن").action)
        assertEquals(ReminderCommandParser.Action.CANCEL_ALL,
            ReminderCommandParser.parse("همگی یادآوری‌ها رو پاک کن").action)
        assertEquals(ReminderCommandParser.Action.CANCEL_MATCHING,
            ReminderCommandParser.parse("لغو یادآوری جلسه فردا").action)
        assertEquals("جلسه فردا",
            ReminderCommandParser.parse("لغو یادآوری جلسه فردا").titleQuery)
        assertEquals(ReminderCommandParser.Action.CANCEL_NEEDS_TITLE,
            ReminderCommandParser.parse("یادآوری رو حذف کن").action)
        assertEquals(ReminderCommandParser.Action.NONE,
            ReminderCommandParser.parse("فردا ساعت ۹ یادم بنداز خرید کنم").action)
    }

    @Test fun classifiesReminderManagementAsTypedActions() {
        assertEquals(PersianCommandUnderstanding.Operation.LIST,
            PersianCommandUnderstanding.understand("یادآوری‌های من رو بخون").operation)
        assertEquals(PersianCommandUnderstanding.Operation.CANCEL,
            PersianCommandUnderstanding.understand("یادآوری جلسه فردا رو لغو کن").operation)
        assertTrue(PersianCommandUnderstanding.isCompatibleAction(
            PersianCommandUnderstanding.understand("یادآوری جلسه فردا رو لغو کن")
        ))
    }

}
