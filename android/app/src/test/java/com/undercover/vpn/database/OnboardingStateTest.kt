package com.undercover.vpn.database

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingStateTest {

    @Test
    fun skipsOnboardingWhenAnyPersistentFlagOrProfileExists() {
        assertTrue(OnboardingPolicy.shouldSkipOnboarding(roomHasSeen = true, prefsHasSeen = false, selectedProfileId = -1L, hasExistingProfiles = false))
        assertTrue(OnboardingPolicy.shouldSkipOnboarding(roomHasSeen = false, prefsHasSeen = true, selectedProfileId = -1L, hasExistingProfiles = false))
        assertTrue(OnboardingPolicy.shouldSkipOnboarding(roomHasSeen = false, prefsHasSeen = false, selectedProfileId = 1L, hasExistingProfiles = false))
        assertTrue(OnboardingPolicy.shouldSkipOnboarding(roomHasSeen = false, prefsHasSeen = false, selectedProfileId = -1L, hasExistingProfiles = true))
    }

    @Test
    fun showsOnboardingOnlyOnFreshInstall() {
        assertFalse(OnboardingPolicy.shouldSkipOnboarding(roomHasSeen = false, prefsHasSeen = false, selectedProfileId = -1L, hasExistingProfiles = false))
    }
}
