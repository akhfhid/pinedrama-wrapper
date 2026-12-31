package id.akhfhid.pinedrama

import id.akhfhid.pinedrama.DramaUrls.Action
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DramaUrlsTest {
    @Test fun dramaPagesStayInside() {
        assertTrue(DramaUrls.isDrama(DramaUrls.HOME))
        assertTrue(DramaUrls.isDrama("https://www.tiktok.com/shortdrama/episode/7721634971286344725/2?lang=id"))
        assertFalse(DramaUrls.isDrama("https://www.tiktok.com/shortdramas"))
        assertEquals(Action.LOAD, DramaUrls.decide("https://www.tiktok.com/shortdrama/episode/1/2"))
    }

    @Test fun genericHomeGoesToDrama() {
        for (u in listOf("https://www.tiktok.com", "https://www.tiktok.com/", "https://www.tiktok.com/foryou?lang=en", "https://www.tiktok.com/explore/"))
            assertEquals(u, Action.HOME, DramaUrls.decide(u))
    }

    @Test fun loginIsAllowed() {
        assertEquals(Action.LOAD, DramaUrls.decide(DramaUrls.LOGIN))
        assertFalse(DramaUrls.isGenericHome(DramaUrls.LOGIN))
        assertEquals(Action.LOAD, DramaUrls.decide("https://access.line.me/oauth2/v2.1/authorize"))
        assertEquals(Action.LOAD, DramaUrls.decide("https://www.tiktok.com/login/phone-or-email"))
        assertEquals(Action.LOAD, DramaUrls.decide("https://accounts.google.com/o/oauth2/auth?x=a|b"))
    }

    @Test fun onlyTikTokShortLinksOpenTheApp() {
        assertTrue(DramaUrls.isAppLink("https://www.tiktok.com/t/ZS9mrNYLthBhs-MpclD/"))
        assertFalse(DramaUrls.isAppLink("https://www.tiktok.com/tag/drama"))
        assertFalse(DramaUrls.isAppLink("http://www.tiktok.com/t/abc/"))
        assertFalse(DramaUrls.isAppLink("https://www.tiktok.com.evil.example/t/abc/"))
    }

    @Test fun nativeAppAndDownloadAreBlocked() {
        assertEquals(Action.BLOCK, DramaUrls.decide("snssdk1180://aweme"))
        assertEquals(Action.BLOCK, DramaUrls.decide("intent://x#Intent;end"))
        assertEquals(Action.BLOCK, DramaUrls.decide("https://www.tiktok.com/download"))
    }

    @Test fun lookalikeHostsAreExternal() {
        assertEquals(Action.EXTERNAL, DramaUrls.decide("https://eviltiktok.com/shortdrama"))
        assertEquals(Action.EXTERNAL, DramaUrls.decide("https://tiktok.com.evil.example/foryou"))
        assertEquals(Action.EXTERNAL, DramaUrls.decide("https://notfacebook.com/"))
    }

    @Test fun setelahLoginKembaliKeEpisodeYangDipilih() {
        val episode = "https://www.tiktok.com/shortdrama/episode/123/4"
        val login = "https://www.tiktok.com/login/qrcode?lang=id&redirect_url="
        assertEquals(episode, DramaUrls.afterLogin(login + "https%3A%2F%2Fwww.tiktok.com%2Fshortdrama%2Fepisode%2F123%2F4"))
        assertEquals(DramaUrls.HOME, DramaUrls.afterLogin(login + "https%3A%2F%2Fcontoh.com%2Fshortdrama"))
        assertEquals(DramaUrls.HOME, DramaUrls.afterLogin(login + "%zz"))
        assertEquals(DramaUrls.HOME, DramaUrls.afterLogin(null))
    }
}
