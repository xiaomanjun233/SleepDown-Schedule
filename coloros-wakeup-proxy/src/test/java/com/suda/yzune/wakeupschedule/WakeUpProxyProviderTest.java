package com.suda.yzune.wakeupschedule;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public final class WakeUpProxyProviderTest {
    private static final String SELF = "com.suda.yzune.wakeupschedule";
    private static final String SLEEPDOWN = "com.xiaomanjun.sleepdownschedule";
    private static final int USER_APP_UID = 10234;
    private static final int SYSTEM_UID = 1000;

    @Test
    public void emptyCourseArrayIsAValidFreshSnapshot() {
        assertTrue(WakeUpSourceResponsePolicy.isUsable(0, "[]"));
    }

    @Test
    public void failedOrBlankResponsesAreRejected() {
        assertFalse(WakeUpSourceResponsePolicy.isUsable(-1, "[]"));
        assertFalse(WakeUpSourceResponsePolicy.isUsable(0, ""));
        assertFalse(WakeUpSourceResponsePolicy.isUsable(0, null));
    }

    @Test
    public void readCallerAllowsSystemAppsSelfAndSignedSleepDownOnly() {
        assertTrue(WakeUpSourceResponsePolicy.isAuthorizedReadCaller(SYSTEM_UID, "android", SELF, false, false));
        assertTrue(WakeUpSourceResponsePolicy.isAuthorizedReadCaller(USER_APP_UID, "com.coloros.assistantscreen", SELF, false, true));
        assertTrue(WakeUpSourceResponsePolicy.isAuthorizedReadCaller(USER_APP_UID, SELF, SELF, false, false));
        assertTrue(WakeUpSourceResponsePolicy.isAuthorizedReadCaller(USER_APP_UID, SLEEPDOWN, SELF, true, false));

        // Arbitrary third-party apps and unsigned SleepDown impersonators must be denied.
        assertFalse(WakeUpSourceResponsePolicy.isAuthorizedReadCaller(USER_APP_UID, "com.evil.scraper", SELF, false, false));
        assertFalse(WakeUpSourceResponsePolicy.isAuthorizedReadCaller(USER_APP_UID, SLEEPDOWN, SELF, false, false));
        assertFalse(WakeUpSourceResponsePolicy.isAuthorizedReadCaller(USER_APP_UID, null, SELF, false, false));
    }

    @Test
    public void expireCallerAllowsOnlySelfOrSignedSleepDown() {
        assertTrue(WakeUpSourceResponsePolicy.isAuthorizedExpireCaller(SELF, SELF, false));
        assertTrue(WakeUpSourceResponsePolicy.isAuthorizedExpireCaller(SLEEPDOWN, SELF, true));

        assertFalse(WakeUpSourceResponsePolicy.isAuthorizedExpireCaller("com.evil.dos", SELF, false));
        assertFalse(WakeUpSourceResponsePolicy.isAuthorizedExpireCaller(SLEEPDOWN, SELF, false));
        assertFalse(WakeUpSourceResponsePolicy.isAuthorizedExpireCaller(null, SELF, false));
    }
}
