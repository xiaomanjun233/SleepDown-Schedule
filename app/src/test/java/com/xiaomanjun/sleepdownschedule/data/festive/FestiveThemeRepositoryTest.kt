package com.xiaomanjun.sleepdownschedule.data.festive

import android.app.Application
import android.content.Context
import com.xiaomanjun.sleepdownschedule.data.preferences.FestiveThemePreferences
import com.xiaomanjun.sleepdownschedule.domain.festive.LunarCalendarResolver
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class FestiveThemeRepositoryTest {

    private lateinit var context: Context
    private lateinit var prefs: FestiveThemePreferences

    private val fakeWebpBytes = byteArrayOf(0x52, 0x49, 0x46, 0x46, 0x10, 0x00, 0x00, 0x00, 0x57, 0x45, 0x42, 0x50)
    private val fakeWebpSha = FestiveThemeRepository.sha256Hex(fakeWebpBytes)

    private val themeJsonBytes: ByteArray by lazy {
        """
        {
          "protocolVersion": 1,
          "id": "christmas",
          "version": 1,
          "nameZh": "圣诞节",
          "nameEn": "Christmas",
          "assistantCorner": {
            "kind": "image",
            "asset": "assets/christmas_corner.webp",
            "sha256": "$fakeWebpSha",
            "widthDp": 54,
            "heightDp": 54
          }
        }
        """.trimIndent().toByteArray(Charsets.UTF_8)
    }

    private val indexJsonBytes: ByteArray by lazy {
        val themeSha = FestiveThemeRepository.sha256Hex(themeJsonBytes)
        """
        {
          "protocolVersion": 1,
          "revision": 1,
          "refreshIntervalHours": 24,
          "holidays": [
            {
              "id": "christmas",
              "nameZh": "圣诞节",
              "nameEn": "Christmas",
              "version": 1,
              "path": "themes/christmas.json",
              "sha256": "$themeSha",
              "priority": 10,
              "schedule": {
                "type": "solar_range",
                "startMonth": 12, "startDay": 23,
                "endMonth": 12, "endDay": 26
              }
            }
          ]
        }
        """.trimIndent().toByteArray(Charsets.UTF_8)
    }

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        FestiveThemeRepository.rootDir(context).deleteRecursively()
        val sp = context.getSharedPreferences("festive_test_${System.nanoTime()}", Context.MODE_PRIVATE)
        prefs = FestiveThemePreferences.createForTest(sp)
    }

    @Test
    fun performsZeroNetworkCallsBeforeExplicitConsent() = runBlocking {
        val calls = AtomicInteger(0)
        val repo = FestiveThemeRepository(
            preferencesProvider = { prefs },
            lunarResolver = LunarCalendarResolver { null },
            remotesOverride = listOf("https://gitee.test", "https://github.test"),
            downloader = { _, _ ->
                calls.incrementAndGet()
                throw AssertionError("Network must not be called before consent")
            },
        )

        assertNull(repo.syncIfAllowed(context, today = LocalDate.of(2026, 12, 25), force = true))
        assertEquals(0, calls.get())

        prefs.decline()
        assertNull(repo.syncIfAllowed(context, today = LocalDate.of(2026, 12, 25), force = true))
        assertEquals(0, calls.get())

        // Even after opting into festive themes, sync stays blocked while overall privacy consent is absent.
        prefs.acceptAndEnable()
        assertNull(repo.syncIfAllowed(context, today = LocalDate.of(2026, 12, 25), force = true))
        assertEquals(0, calls.get())
    }

    @Test
    fun fallsBackFromGiteeToGithubAndRestoresOfflineCache() = runBlocking {
        val requestedUrls = mutableListOf<String>()
        val repo = FestiveThemeRepository(
            preferencesProvider = { prefs },
            lunarResolver = LunarCalendarResolver { null },
            remotesOverride = listOf("https://gitee.test", "https://github.test"),
            consentProvider = { true },
            downloader = { url, _ ->
                requestedUrls += url
                when {
                    url.startsWith("https://gitee.test") -> throw IOException("Gitee down")
                    url == "https://github.test/index.json" -> indexJsonBytes
                    url == "https://github.test/themes/christmas.json" -> themeJsonBytes
                    url == "https://github.test/assets/christmas_corner.webp" -> fakeWebpBytes
                    else -> throw IOException("Unexpected url: $url")
                }
            },
        )

        val active = repo.acceptAndSync(context, today = LocalDate.of(2026, 12, 25))
        assertNotNull(active)
        assertEquals("christmas", active!!.pack.id)
        assertEquals(1, active.assetFiles.size)
        // Gitee tried first for index, failed, fell back to GitHub; subsequent fetches go straight to GitHub.
        assertEquals("https://gitee.test/index.json", requestedUrls[0])
        assertEquals("https://github.test/index.json", requestedUrls[1])
        assertEquals("https://github.test/themes/christmas.json", requestedUrls[2])
        assertEquals("https://github.test/assets/christmas_corner.webp", requestedUrls[3])

        // Offline startup restore on a fresh repository instance succeeds with zero network.
        val offlineRepo = FestiveThemeRepository(
            preferencesProvider = { prefs },
            lunarResolver = LunarCalendarResolver { null },
            remotesOverride = listOf("https://gitee.test", "https://github.test"),
            consentProvider = { true },
            downloader = { _, _ -> throw IOException("Offline") },
        )
        offlineRepo.restoreCachedIfAllowed(context, today = LocalDate.of(2026, 12, 25))
        assertEquals("christmas", offlineRepo.activeTheme.value?.pack?.id)

        // Turning off immediately clears active theme.
        assertNull(offlineRepo.setEnabled(context, enabled = false, today = LocalDate.of(2026, 12, 25)))
        assertNull(offlineRepo.activeTheme.value)
    }

    @Test
    fun detectsAndParsesGiteeAntiHotlinkRedirectPage() {
        val html = """
            <html><body><a href="https://raw.giteeusercontent.com/xiaomanjun233/SleepDown-Themes/raw/main/index.json?token=abc&amp;expires=999">redirected</a></body></html>
        """.trimIndent().toByteArray(Charsets.UTF_8)

        assertTrue(FestiveThemeRepository.isGiteeAntiHotlinkPage(html))
        assertEquals(
            "https://raw.giteeusercontent.com/xiaomanjun233/SleepDown-Themes/raw/main/index.json?token=abc&expires=999",
            FestiveThemeRepository.extractGiteeSignedUrl(html),
        )
        assertFalse(FestiveThemeRepository.isGiteeAntiHotlinkPage("""{"protocolVersion":1}""".toByteArray()))
    }
}
