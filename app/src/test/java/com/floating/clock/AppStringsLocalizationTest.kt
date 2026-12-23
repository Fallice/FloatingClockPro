package com.floating.clock

import com.floating.clock.ui.theme.SupportedLanguageOptions
import com.floating.clock.ui.theme.getAppStrings
import org.junit.Assert.assertTrue
import org.junit.Test

class AppStringsLocalizationTest {
    @Test
    fun allSupportedLanguagesDefineCalibratedAndReviewStrings() {
        val explicitCodes = SupportedLanguageOptions
            .map { it.code }
            .filter { it != "system" }

        assertTrue(explicitCodes.isNotEmpty())
        explicitCodes.forEach { code ->
            val strings = getAppStrings(code)
            assertTrue("Missing widgetSyncCalibrated for $code", strings.widgetSyncCalibrated.isNotBlank())
            assertTrue("Missing reviewModalTitle for $code", strings.reviewModalTitle.isNotBlank())
            assertTrue("Missing reviewModalDescription for $code", strings.reviewModalDescription.isNotBlank())
            assertTrue("Missing reviewModalActionBtn for $code", strings.reviewModalActionBtn.isNotBlank())
            assertTrue("Missing reviewModalLaterBtn for $code", strings.reviewModalLaterBtn.isNotBlank())
            assertTrue("Missing reviewStoreUnavailableToast for $code", strings.reviewStoreUnavailableToast.isNotBlank())
        }
    }
}
