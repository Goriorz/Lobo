package com.music.spotui.data.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtistLogoResolverTest {

    @Test
    fun normalizeTitleAndCleanAlbumSuffixes() {
        assertEquals("hindia", ArtistLogoResolver.normalizeTitle("  Hindia  "))
        assertEquals("feast", ArtistLogoResolver.normalizeTitle(".Feast"))
        assertEquals("beyonce", ArtistLogoResolver.normalizeTitle("Beyoncé"))
        assertEquals("sheila on 7", ArtistLogoResolver.normalizeTitle("Sheila On 7"))

        assertEquals(
            "Menari dengan Bayangan",
            ArtistLogoResolver.cleanAlbumQuery("Menari dengan Bayangan (Deluxe Edition)"),
        )
        assertEquals(
            "OK Computer",
            ArtistLogoResolver.cleanAlbumQuery("OK Computer - 2017 Remaster"),
        )
        assertEquals(
            "AM",
            ArtistLogoResolver.cleanAlbumQuery("AM (Explicit) [Bonus Track Version]"),
        )
    }

    @Test
    fun extractSpotifyIdValidatesTypeAndFormat() {
        assertEquals(
            "51kyrUsNVqeliyLBoqle7s",
            ArtistLogoResolver.extractSpotifyId("spotify:artist:51kyrUsNVqeliyLBoqle7s", "artist"),
        )
        assertNull(ArtistLogoResolver.extractSpotifyId("spotify:artist:51kyrUsNVqeliyLBoqle7s", "album"))
        assertNull(ArtistLogoResolver.extractSpotifyId("ytmusic:artist:UC1234567890", "artist"))
    }

    @Test
    fun parseTheAudioDbMatchesExactAndAlternateAndUpgradesHttps() {
        val json = """
            {
              "artists": [
                {
                  "strArtist": "Coldplay",
                  "strArtistAlternate": "Cold Play",
                  "strArtistLogo": "http://www.theaudiodb.com/images/media/artist/logo/coldplay.png"
                }
              ]
            }
        """.trimIndent()
        assertEquals(
            "https://www.theaudiodb.com/images/media/artist/logo/coldplay.png",
            ArtistLogoResolver.parseTheAudioDbArtistLogo(json, "Coldplay"),
        )
        assertEquals(
            "https://www.theaudiodb.com/images/media/artist/logo/coldplay.png",
            ArtistLogoResolver.parseTheAudioDbArtistLogo(json, "Cold Play"),
        )
        assertNull(ArtistLogoResolver.parseTheAudioDbArtistLogo(json, "Radiohead"))
    }

    @Test
    fun parseWikidataPrefersP154LogoAndFallsBackToP109SignatureForHindia() {
        val searchJson = """{"query":{"search":[{"title":"Q65208069"}]}}"""
        assertEquals(listOf("Q65208069"), ArtistLogoResolver.parseWikidataSearchIds(searchJson))

        val hindiaEntityJson = """
            {
              "entities": {
                "Q65208069": {
                  "labels": {"id": {"value": "Hindia"}},
                  "claims": {
                    "P1902": [{"rank": "normal", "mainsnak": {"datavalue": {"value": "51kyrUsNVqeliyLBoqle7s"}}}],
                    "P109": [{"rank": "normal", "mainsnak": {"datavalue": {"value": "Signature Baskara Putra (Hindia).svg"}}}]
                  }
                }
              }
            }
        """.trimIndent()
        val hindiaMatch = ArtistLogoResolver.parseWikidataEntityLogo(
            json = hindiaEntityJson,
            entityIds = listOf("Q65208069"),
            kind = ArtistLogoResolver.Kind.ARTIST,
            expectedName = "Hindia",
            trustExactId = true,
        )
        val match = requireNotNull(hindiaMatch)
        assertNull(match.logoUrl)
        val sigUrl = requireNotNull(match.signatureUrl)
        assertTrue(sigUrl.startsWith("https://commons.wikimedia.org/wiki/Special:FilePath/"))
        assertTrue(sigUrl.endsWith("?width=800"))

        val bandEntityJson = """
            {
              "entities": {
                "Q45188": {
                  "labels": {"en": {"value": "Coldplay"}},
                  "claims": {
                    "P31": [{"rank": "normal", "mainsnak": {"datavalue": {"value": {"id": "Q215380"}}}}],
                    "P154": [
                      {"rank": "deprecated", "mainsnak": {"datavalue": {"value": "Old_bad.svg"}}},
                      {"rank": "normal", "mainsnak": {"datavalue": {"value": "Coldplay_normal.svg"}}},
                      {"rank": "preferred", "mainsnak": {"datavalue": {"value": "Coldplay_logo.svg"}}}
                    ]
                  }
                }
              }
            }
        """.trimIndent()
        val bandMatch = ArtistLogoResolver.parseWikidataEntityLogo(
            json = bandEntityJson,
            entityIds = listOf("Q45188"),
            kind = ArtistLogoResolver.Kind.ARTIST,
            expectedName = "Coldplay",
            trustExactId = false,
        )
        assertEquals(
            "https://commons.wikimedia.org/wiki/Special:FilePath/Coldplay_logo.svg?width=800",
            bandMatch?.logoUrl,
        )
    }

    @Test
    fun parseWikidataRejectsNonMusicBrandOnNameSearch() {
        val companyJson = """
            {
              "entities": {
                "Q312": {
                  "labels": {"en": {"value": "Apple"}},
                  "claims": {
                    "P31": [{"rank": "normal", "mainsnak": {"datavalue": {"value": {"id": "Q4830453"}}}}],
                    "P154": [{"rank": "preferred", "mainsnak": {"datavalue": {"value": "Apple_logo_black.svg"}}}]
                  }
                }
              }
            }
        """.trimIndent()
        assertNull(
            ArtistLogoResolver.parseWikidataEntityLogo(
                json = companyJson,
                entityIds = listOf("Q312"),
                kind = ArtistLogoResolver.Kind.ARTIST,
                expectedName = "Apple",
                trustExactId = false,
            ),
        )
    }

    @Test
    fun parseLogopediaAcceptsHindiaMusicPageAndRejectsNonMusicBrand() {
        val hindiaJson = """
            {
              "query": {
                "pages": [
                  {
                    "title": "Hindia",
                    "thumbnail": {"source": "https://static.wikia.nocookie.net/logopedia/images/a/ab/Hindia_logo.svg/revision/latest/scale-to-width-down/800"},
                    "categories": [
                      {"title": "Category:Music"},
                      {"title": "Category:Musicians from Indonesia"},
                      {"title": "Category:Indie musicians"}
                    ]
                  }
                ]
              }
            }
        """.trimIndent()
        val match = ArtistLogoResolver.parseLogopediaQueryPages(
            json = hindiaJson,
            kind = ArtistLogoResolver.Kind.ARTIST,
            expectedName = "Hindia",
        )
        assertNotNull(match)
        assertEquals("Hindia", match!!.pageTitle)
        assertEquals(
            "https://static.wikia.nocookie.net/logopedia/images/a/ab/Hindia_logo.svg/revision/latest/scale-to-width-down/800",
            match.imageUrl,
        )

        val nonMusicJson = """
            {
              "query": {
                "pages": [
                  {
                    "title": "Muse (software)",
                    "thumbnail": {"source": "https://static.wikia.nocookie.net/logopedia/images/x/xy/Muse.png"},
                    "categories": [
                      {"title": "Category:Software"},
                      {"title": "Category:Adobe"}
                    ]
                  }
                ]
              }
            }
        """.trimIndent()
        assertNull(
            ArtistLogoResolver.parseLogopediaQueryPages(
                json = nonMusicJson,
                kind = ArtistLogoResolver.Kind.ARTIST,
                expectedName = "Muse",
            ),
        )
    }

    @Test
    fun parseLogopediaImageInfoPrefersLatestYearLogoAndSkipsWikiIcons() {
        val imagesJson = """
            {
              "query": {
                "pages": [
                  {
                    "title": "File:Flag_of_Indonesia.svg",
                    "imageinfo": [{"mime": "image/svg+xml", "width": 800, "height": 500, "thumburl": "https://static.wikia.nocookie.net/flag.png"}]
                  },
                  {
                    "title": "File:Hindia_2019.svg",
                    "imageinfo": [{"mime": "image/svg+xml", "width": 800, "height": 300, "thumburl": "https://static.wikia.nocookie.net/hindia_2019.png"}]
                  },
                  {
                    "title": "File:Hindia_2023.svg",
                    "imageinfo": [{"mime": "image/svg+xml", "width": 800, "height": 300, "thumburl": "https://static.wikia.nocookie.net/hindia_2023.png"}]
                  }
                ]
              }
            }
        """.trimIndent()
        assertEquals(
            "https://static.wikia.nocookie.net/hindia_2023.png",
            ArtistLogoResolver.parseLogopediaImageInfo(imagesJson, "Hindia"),
        )
    }

    @Test
    fun logoImageProcessorTrimsAndRecolorsDarkMonochromeLogoToWhite() {
        val w = 100
        val h = 60
        val pixels = IntArray(w * h) { 0x00000000 }
        // Draw an opaque black bar in the center (x=20..79, y=20..39).
        for (y in 20 until 40) {
            for (x in 20 until 80) {
                pixels[y * w + x] = 0xFF0A0A0A.toInt()
            }
        }
        val result = LogoImageProcessor.processPixels(pixels, w, h)
        assertNotNull(result)
        // Trimmed tightly with 2px safety padding: width = 60 + 4 = 64, height = 20 + 4 = 24.
        assertEquals(64, result!!.width)
        assertEquals(24, result.height)
        // Center pixel should now be bright white on dark theme.
        val centerPx = result.pixels[(result.height / 2) * result.width + (result.width / 2)]
        val r = (centerPx ushr 16) and 0xFF
        val g = (centerPx ushr 8) and 0xFF
        val b = centerPx and 0xFF
        assertTrue("Expected dark monochrome logo to invert bright, got ($r,$g,$b)", r >= 240 && g >= 240 && b >= 240)
    }

    @Test
    fun logoImageProcessorPreservesColorfulLogoAndRejectsOpaquePhoto() {
        // Colorful red/gold logo on transparent background -> colors stay intact.
        val w = 80
        val h = 40
        val logo = IntArray(w * h) { 0x00000000 }
        for (y in 10 until 30) {
            for (x in 10 until 70) {
                logo[y * w + x] = 0xFFE53935.toInt()
            }
        }
        val kept = LogoImageProcessor.processPixels(logo, w, h)
        assertNotNull(kept)
        val center = kept!!.pixels[(kept.height / 2) * kept.width + (kept.width / 2)]
        assertEquals(0xFFE53935.toInt(), center)

        // Opaque colorful gradient photo -> rejected so no square cover is shown as a logo.
        val photo = IntArray(80 * 80) { i ->
            val x = i % 80
            val y = i / 80
            (0xFF shl 24) or ((x * 3) shl 16) or ((y * 3) shl 8) or 120
        }
        assertNull(LogoImageProcessor.processPixels(photo, 80, 80, allowOpaque = false))
    }

    @Test
    fun logoImageProcessorConvertsBlackOnWhiteLogoToTransparentWhite() {
        val w = 80
        val h = 40
        val pixels = IntArray(w * h) { 0xFFFFFFFF.toInt() }
        for (y in 12 until 28) {
            for (x in 16 until 64) {
                pixels[y * w + x] = 0xFF101010.toInt()
            }
        }
        val out = LogoImageProcessor.processPixels(pixels, w, h)
        assertNotNull(out)
        // Outer corner of padded crop should be transparent, center should be opaque white.
        val cornerAlpha = (out!!.pixels[0] ushr 24) and 0xFF
        val center = out.pixels[(out.height / 2) * out.width + (out.width / 2)]
        val centerAlpha = (center ushr 24) and 0xFF
        val centerR = (center ushr 16) and 0xFF
        assertEquals(0, cornerAlpha)
        assertTrue(centerAlpha >= 220)
        assertEquals(255, centerR)
    }
}
