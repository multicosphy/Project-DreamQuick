package com.dreamquick.app.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageFootprintTest {
    @Test fun systemTotalIncludesCacheAndFilesExactlyOnce() {
        val footprint = checkNotNull(StorageFootprint.fromAndroid(66_000_000L, 390_000_000L, 6_000_000L))
        val stats = DiskStats(4_000_000L, 2_000_000L, footprint, false)
        assertEquals(384_000_000L, footprint.dataExcludingCache)
        assertEquals(456_000_000L, footprint.total)
        assertEquals(456_000_000L, stats.displayedBytes(370_000_000L))
        assertEquals(456_000_000L, stats.displayedBytes(null))
    }

    @Test fun unavailableSystemStatsShowOnlyKnownPrivateFiles() {
        val stats = DiskStats(120L, 80L, null, false)
        assertEquals(200L, stats.displayedBytes(0L))
        assertEquals(270L, stats.displayedBytes(70L))
        assertNull(stats.displayedBytes(null))
    }

    @Test fun invalidSystemCountersDoNotProduceMisleadingTotals() {
        assertNull(StorageFootprint.fromAndroid(0L, 0L, 0L))
        assertNull(StorageFootprint.fromAndroid(1L, 10L, 11L))
        assertNull(StorageFootprint.fromAndroid(1L, 10L, -1L))
        assertNull(StorageFootprint.fromAndroid(1L, Long.MAX_VALUE, 0L))
        assertEquals(9L, StorageFootprint.fromAndroid(9L, 0L, 0L)?.total)
    }

    @Test fun previewAndUnverifiedInstallersNeverOfferPlayDownloads() {
        val app = "com.dreamquick.app"
        assertTrue(canUsePlay(app, "com.android.vending"))
        assertFalse(canUsePlay("$app.preview", "com.android.vending"))
        assertFalse(canUsePlay(app, "com.android.packageinstaller"))
        assertFalse(canUsePlay(app, "com.android.shell"))
        assertFalse(canUsePlay(app, null))
    }
}
