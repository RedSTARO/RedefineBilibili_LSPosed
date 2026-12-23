package com.redstar.redefinebili.roaming

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareTest {
    private val video = "https://www.bilibili.com/video/BV1xx411c7mD/"

    @Test fun preservePlaybackAndCommentParametersWithExactEncoding() {
        val query = "p=2&start_progress=1919&comment_on=1&comment_root_id=234&comment_secondary_id=345&" +
            "itemsId=1&topic_id=2&type=3&k=a+b&k=%26p%3D1&empty=#reply123"
        assertEquals("$video?$query", cleanShareLink("$video?share_source=copy&vd_source=1&$query"))
        assertEquals(video, cleanShareLink("$video?p=1&share_medium=android&spm_id_from=abc"))
        assertEquals("$video#reply?share_source=a", cleanShareLink("$video?vd_source=b#reply?share_source=a"))
        assertEquals("https://t.bilibili.com/7?mid=4", cleanShareLink("https://t.bilibili.com/7?mid=4&share_session_id=2"))
        assertEquals("${video}?p=1&p=2", cleanShareLink("${video}?p=1&share_source=copy&p=2"))
        assertEquals("https://b23.tv/AbC?p=1", cleanShareLink("https://b23.tv/AbC?p=1&share_medium=x"))
    }

    @Test fun cleanOnlyKnownContentPathsNotGeneralPagesOnTheSameDomain() {
        for (path in listOf("bangumi/play/ep42", "bangumi/play/ss24/", "read/cv456", "opus/555", "dynamic/321", "video/av4")) {
            val raw = "https://m.bilibili.com/$path"
            assertEquals(raw, cleanShareLink("$raw?share_source=copy"))
        }
        for (path in listOf("video/av4/edit", "video/BV1", "video/", "opus/feed", "read/cv0", "bangumi/play/abc")) {
            val raw = "https://www.bilibili.com/$path?share_source=copy"
            assertEquals(raw, cleanShareLink(raw))
        }
    }

    @Test fun leaveUnsupportedMalformedAndProtectedLinksIntact() {
        for (raw in listOf(
            "https://notbilibili.com/video/av4?p=1", "https://www.bilibili.com.e.invalid/video/av1?share_source=x",
            "https://www.bilibili.com@evil.invalid/video/av9?p=1", "https://www.bilibili.com/account?vd_source=x",
            "https://example.org/?next=$video?share_source=x", "https://b23.tv/?vd_source=5", "bilibili://video/1?p=1",
            "$video?share_source=x&sign=abc", "$video?w_rid=4&share_source=x", "$video?share_source=x%XY",
            "$video?%73ign=abc&share_source=copy", "https://b23.tv/x/y?vd_source=5",
            "https://www.bilibili.com:8080/video/av2?share_source=x", "$video?value=a%26share_source%3Dx",
        )) {
            assertEquals(raw, cleanShareLink(raw))
            assertEquals(raw, cleanShareText(raw))
        }
    }

    @Test fun handleEmbeddedLinksAndPunctuationWithoutExpandingShortUrls() {
        val text = "【标题】$video?share_plat=3&p=3，短链（https://b23.tv/AbC?share_source=copy）。\n(https://b23.tv/q?share_tag=xx)!"
        val clean = "【标题】$video?p=3，短链（https://b23.tv/AbC）。\n(https://b23.tv/q)!"
        assertEquals(clean, cleanShareText(text))
        assertEquals(clean, cleanShareText(clean))
    }

    @Test fun routeOnlyUnambiguousStoryVideosWithNoOtherChanges() {
        val path = "bilibili://video/123"
        assertEquals(path, ordinaryVideoRoute("bilibili://story/123"))
        assertEquals("$path?p=3#reply", ordinaryVideoRoute("bilibili://story/123?-Arouter=story&p=3&-Atype=story#reply"))
        assertEquals("$video?t=5", ordinaryVideoRoute("$video?-Atype=story&t=5"))
        assertEquals("$path?next=x%26-Atype%3Dstory", ordinaryVideoRoute("$path?next=x%26-Atype%3Dstory&-Arouter=story"))
        for (other in listOf("bilibili://story/playlist", "bilibili://story/123/45", "bilibili://story/3?sign=a",
            "bilibili://story/0", "bilibili://video/123?-Atype=storyboard", "bilibili://live/123?-Arouter=story",
            "bilibili://story/123?Signature=x&-Atype=story", "bilibili://story/av123", "bilibili://story/BV1xx411c7mD",
            "https://m.example/video/av4?-Arouter=story", "bilibili://story/?aid=543", "x://story/123")) {
            assertEquals(other, ordinaryVideoRoute(other))
        }
    }

    @Test fun onlyPreferTheAlreadyAvailableNumericId() {
        val bv = "BV1xx411c7mD"
        assertEquals("123", displayId("123", bv, bv))
        assertEquals("av12", displayId("av12", bv, bv))
        for (av in listOf(null, "", "0", "av", "avX", "av-3", "01", "9".repeat(20))) assertEquals(bv, displayId(av, bv, bv))
        for (bad in listOf("BV1", "BV1xx411c7mI", "BV1xx411c7mD?")) assertEquals(bad, displayId("av3", bad, bad))
        assertNull(displayId("av3", bv, null))
        assertEquals("other", displayId("av3", bv, "other"))
    }

    @Test fun uploadFlagsNeverIncludeDownloadCacheOrOtherPreferences() {
        for (name in listOf("p2p_upload", "p2p_hot_push", "p2p_live_download_upload")) {
            assertTrue(isUploadFlag("ijkplayer.$name"))
        }
        for (name in listOf(null, "p2p_upload", "ijkplayer.p2p_download", "ijkplayer.p2p_cache_to_disk",
            "other.p2p_upload", "ijkplayer.p2p_upload_speed")) assertFalse(isUploadFlag(name))
    }
}
