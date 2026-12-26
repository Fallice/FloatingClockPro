package com.floating.clock

import com.floating.clock.ui.theme.StandardTimezoneHubs
import com.floating.clock.ui.theme.SupportedLanguageOptions
import com.floating.clock.ui.theme.getAppStrings
import com.floating.clock.ui.theme.getProSkinStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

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
            // Remove Ads & StandBy v1.6.0 strings
            assertTrue("Missing removeAdsTag for $code", strings.removeAdsTag.isNotBlank())
            assertTrue("Missing removeAdsTitle for $code", strings.removeAdsTitle.isNotBlank())
            assertTrue("Missing removeAdsBuyBtn for $code", strings.removeAdsBuyBtn.isNotBlank())
            assertTrue("Missing removeAdsRestoreBtn for $code", strings.removeAdsRestoreBtn.isNotBlank())
            assertTrue("Missing removeAdsActiveBadge for $code", strings.removeAdsActiveBadge.isNotBlank())
            assertTrue("Missing homeSyncActionLabel for $code", strings.homeSyncActionLabel.isNotBlank())
            assertTrue("Missing homeStandbyActionLabel for $code", strings.homeStandbyActionLabel.isNotBlank())
            assertTrue("Missing settingStandbyTitle for $code", strings.settingStandbyTitle.isNotBlank())
            assertTrue("Missing standbyStyleClassic for $code", strings.standbyStyleClassic.isNotBlank())
            assertTrue("Missing standbyStyleDual for $code", strings.standbyStyleDual.isNotBlank())
            assertTrue("Missing tileStandbyLabel for $code", strings.tileStandbyLabel.isNotBlank())
            assertTrue("Missing standbyPrimaryTimeLabel for $code", strings.standbyPrimaryTimeLabel.isNotBlank())
            assertTrue("Missing standbyTelemetryLabel for $code", strings.standbyTelemetryLabel.isNotBlank())
            assertTrue("Missing standbyQuartzSpec for $code", strings.standbyQuartzSpec.isNotBlank())
            assertTrue("Missing standbyMsOn for $code", strings.standbyMsOn.isNotBlank())
            assertTrue("Missing standbyMsOff for $code", strings.standbyMsOff.isNotBlank())
            assertTrue("Missing standbyCol1 for $code", strings.standbyCol1.isNotBlank())
            assertTrue("Missing standbyCol2 for $code", strings.standbyCol2.isNotBlank())
            assertTrue("Missing settingsGroupClockDisplay for $code", strings.settingsGroupClockDisplay.isNotBlank())
            assertTrue("Missing settingsGroupAppearance for $code", strings.settingsGroupAppearance.isNotBlank())
            assertTrue("Missing settingsGroupSystem for $code", strings.settingsGroupSystem.isNotBlank())
            assertTrue("Missing settingQuickTilesTitle for $code", strings.settingQuickTilesTitle.isNotBlank())
            assertTrue("Missing quickTilesStep1 for $code", strings.quickTilesStep1.isNotBlank())
            assertTrue("Missing standbyPreviewCaption for $code", strings.standbyPreviewCaption.isNotBlank())
            assertTrue("Missing skinNameDark for $code", strings.skinNameDark.isNotBlank())
            assertTrue("Missing skinNameLight for $code", strings.skinNameLight.isNotBlank())
            assertTrue("Missing hardwareAccuracy001 for $code", strings.hardwareAccuracy001.isNotBlank())
            assertTrue("Missing hardwareRefreshPrefix for $code", strings.hardwareRefreshPrefix.isNotBlank())
            assertTrue("Missing homeWidgetPromptPill for $code", strings.homeWidgetPromptPill.isNotBlank())
            assertTrue("Missing settingWidgetBadgeAdd for $code", strings.settingWidgetBadgeAdd.isNotBlank())
            assertTrue("Missing widgetModalTitle for $code", strings.widgetModalTitle.isNotBlank())
            assertTrue("Missing widgetGuideDialogTitle for $code", strings.widgetGuideDialogTitle.isNotBlank())
            val proStrings = getProSkinStrings(code)
            assertTrue("Missing skinRacingCrimsonName for $code", proStrings.skinRacingCrimsonName.isNotBlank())
            assertTrue("Missing proTrialWatchTitle for $code", proStrings.proTrialWatchTitle.isNotBlank())
            assertTrue("Missing homeCloseAdBtn for $code", proStrings.homeCloseAdBtn.isNotBlank())
            assertTrue("Missing closeAdModalTitle for $code", proStrings.closeAdModalTitle.isNotBlank())
        }
        assertEquals("23:59:59", ProTrialManager.formatCountdown(24L * 3600L * 1000L - 1000L))
        assertTrue("Expected at least 14 languages", explicitCodes.size >= 14)
    }

    @Test
    fun allStandardTimezoneHubsHaveValidIdsAndCleanDisplayNames() {
        assertTrue("Expected at least 20 global timezone hubs", StandardTimezoneHubs.size >= 20)
        val validIds = TimeZone.getAvailableIDs().toSet()
        StandardTimezoneHubs.forEach { hub ->
            assertTrue("Invalid TimeZone id: ${hub.id}", hub.id in validIds)
            assertFalse("Underscore in displayName: ${hub.displayName}", hub.displayName.contains("_"))
            assertFalse("Underscore in headerPillPrefix: ${hub.headerPillPrefix}", hub.headerPillPrefix.contains("_"))
        }
    }
}
