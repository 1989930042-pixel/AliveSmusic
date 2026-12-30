package btm.m.auraplayer.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtraMusicApiTest {
    @Test fun cloudSourcesIncludeSodaBodianKuwoInOrder() {
        assertEquals(
            listOf("netease", "qq", "kugou", "bilibili", "soda", "bodian", "kuwo"),
            CLOUD_MUSIC_SOURCES,
        )
        assertEquals(CLOUD_MUSIC_SOURCES.toSet(), DEFAULT_CLOUD_VISIBLE_SOURCES)
        assertTrue("soda" in homeContentSources && "bodian" in homeContentSources && "kuwo" in homeContentSources)
        assertTrue(isExtraMusicProvider("soda") && isExtraMusicProvider("bodian") && isExtraMusicProvider("kuwo"))
    }

    @Test fun visibleSourcesRoundTripAndRejectUnknown() {
        val selected = setOf("netease", "soda", "kuwo", "unknown")
        assertEquals(listOf("netease", "soda", "kuwo"), normalizeCloudVisibleSources(selected).toList())
        assertEquals(DEFAULT_CLOUD_VISIBLE_SOURCES, normalizeCloudVisibleSources(emptySet()))
    }

    @Test fun searchSourceNormalizationSupportsExtraProviders() {
        assertEquals("soda", AuraSettings.normalizeCloudSearchSource("soda", "netease"))
        assertEquals("bodian", AuraSettings.normalizeCloudSearchSource(null, "bodian"))
        assertEquals("kuwo", AuraSettings.normalizeCloudSearchSource("kuwo", null))
        assertEquals("netease", AuraSettings.normalizeCloudSearchSource("unknown", null))
    }

    @Test fun extraPlaylistPagingUsesSourceSpecificSizes() {
        assertEquals(200, CloudPlaylistPaging.pageSize(PROVIDER_SODA))
        assertEquals(30, CloudPlaylistPaging.pageSize(PROVIDER_BODIAN))
        assertEquals(30, CloudPlaylistPaging.pageSize(PROVIDER_KUWO))
    }

    @Test fun songKeysKeepExtraProvidersIsolated() {
        val soda = Song(1, "a", "b", "", uri = "aura://soda/7654496187366426641", cloud = true, provider = PROVIDER_SODA)
        val bodian = Song(1, "a", "b", "", uri = "aura://bodian/228908", cloud = true, provider = PROVIDER_BODIAN)
        val kuwo = Song(1, "a", "b", "", uri = "aura://kuwo/228908", cloud = true, provider = PROVIDER_KUWO)
        assertEquals("cloud:soda:7654496187366426641", soda.key)
        assertEquals("cloud:bodian:228908", bodian.key)
        assertEquals("cloud:kuwo:228908", kuwo.key)
        assertEquals(3, setOf(soda.key, bodian.key, kuwo.key).size)
    }

    @Test fun lrcBuilderFormatsMilliseconds() {
        val lrc = ExtraMusicApi.extraLrcFromLines(listOf(
            Triple(62_340L, 65_000L, "第二行"),
            Triple(0L, 2_000L, "第一行"),
        ))
        assertEquals("[00:00.00]第一行\n[01:02.34]第二行\n", lrc)
    }

    @Test fun sodaWelfareParsesClaimableActivityAndMembership() {
        val raw = """
            {
              "status_code": 0,
              "treasure": {"config": {"entrance_authorize": true}},
              "activity_free_vip": {
                "start_time_sec": 100,
                "end_time_sec": 4102444800,
                "start_date": "2026-12-01",
                "end_date": "2027-01-01",
                "applied_cnt": 6,
                "latest_apply_date": "2026-12-28",
                "calendar_dates": [{"status": 5}, {"status": 5}],
                "activity_rules": {"title": "活动规则", "content": "每日可领 1 天 VIP"}
              },
              "play_entitlements": {"reward_tasks_time_ms": [180000, 300000], "reward_tasks_finished": 1},
              "membership": {"is_membership": true, "membership_type": "free_vip", "expire_time": 1900000000}
            }
        """.trimIndent()
        val info = ExtraMusicApi.parseSodaWelfareInfo(raw, todayDate = "2026-12-29")
        assertTrue(info.ok)
        assertTrue(info.activityActive)
        assertTrue(info.claimable)
        assertTrue(!info.todayClaimed)
        assertEquals(2, info.pendingDays)
        assertEquals(6, info.appliedCount)
        assertEquals("2026-12-01 ~ 2027-01-01", info.activityPeriod)
        assertEquals(listOf(3, 5), info.taskMinutes)
        assertEquals(1, info.tasksFinished)
        assertTrue(info.vipActive)
        assertEquals("免费 VIP", info.vipLabel)
        assertEquals(1_900_000_000_000L, info.vipExpireAt)
        assertEquals("活动规则", info.rulesTitle)
        assertEquals("每日可领 1 天 VIP", info.rules)
    }

    @Test fun sodaWelfareMarksTodayClaimedAndInactive() {
        val claimed = ExtraMusicApi.parseSodaWelfareInfo(
            """{"status_code":0,"activity_free_vip":{"start_date":"2026-12-01","end_date":"2026-12-31","latest_apply_date":"2026-12-29"},"membership":{"is_membership":false}}""",
            todayDate = "2026-12-29",
        )
        assertTrue(claimed.activityActive)
        assertTrue(claimed.todayClaimed)
        assertTrue(!claimed.claimable)
        assertTrue(!claimed.vipActive)
        val ended = ExtraMusicApi.parseSodaWelfareInfo(
            """{"status_code":0,"activity_free_vip":{"start_date":"2026-10-30","end_date":"2026-11-29"}}""",
            todayDate = "2026-12-29",
        )
        assertTrue(!ended.activityActive)
        assertTrue(!ended.claimable)
        val notLoggedIn = ExtraMusicApi.parseSodaWelfareInfo("""{"status_code":1000003,"status_info":"未登录"}""")
        assertTrue(notLoggedIn.notLoggedIn)
        assertTrue(!notLoggedIn.ok)
    }

    @Test fun sodaFreeVipResultMapsStatuses() {
        val ok = ExtraMusicApi.parseSodaFreeVipResult("""{"status_code":0,"apply_status":0,"toast":"领取成功"}""")
        assertTrue(ok.success)
        assertEquals("领取成功", ok.message)
        val claimed = ExtraMusicApi.parseSodaFreeVipResult("""{"status_code":0,"apply_status":3,"toast":"今天已领取"}""")
        assertTrue(!claimed.success)
        assertEquals(3, claimed.applyStatus)
        assertEquals("今天已领取", claimed.message)
        val risk = ExtraMusicApi.parseSodaFreeVipResult("""{"status_code":0,"apply_status":1}""")
        assertEquals(1, risk.applyStatus)
        assertTrue(risk.message.contains("风控"))
        val ended = ExtraMusicApi.parseSodaFreeVipResult("""{"status_code":0,"apply_status":13}""")
        assertTrue(ended.message.contains("结束"))
        val notLogin = ExtraMusicApi.parseSodaFreeVipResult("""{"status_code":1000003}""")
        assertTrue(notLogin.message.contains("未登录"))
    }

    @Test fun extraHomeApplyLayoutSupportsOrderHideAndDynamicSections() {
        val home = ExtraHome(
            songs = listOf(ExtraHomeSongSection("hot", "热歌", emptyList()), ExtraHomeSongSection("new", "新歌", emptyList())),
            playlists = listOf(ExtraHomePlaylistSection("pl", "精选歌单", emptyList())),
        )
        val layout = HomeSectionLayoutConfig(
            order = listOf("playlist:pl", "song:new", "song:hot"),
            hidden = setOf("song:new"),
        )
        val ordered = home.applyLayout(layout, HomeSectionTarget.SODA)
        assertEquals(listOf("playlist:pl", "song:hot"), ordered.map { it.layoutId })
        assertEquals("精选歌单", ordered.first().title)
        // 未记录的新动态分区按接口顺序追加，已被隐藏的旧 ID 会被裁剪。
        val withHiddenUnknown = layout.copy(hidden = setOf("song:new", "song:removed"))
        assertEquals(listOf("playlist:pl", "song:hot"), home.applyLayout(withHiddenUnknown, HomeSectionTarget.SODA).map { it.layoutId })
        val normalized = HomeSectionLayoutConfig(order = listOf("song:removed", "song:new"), hidden = setOf("song:removed", "song:new"))
            .normalized(HomeSectionTarget.SODA, listOf("song:hot", "song:new", "playlist:pl"))
        assertEquals(setOf("song:new"), normalized.hidden)
        assertTrue("playlist:pl" in normalized.order)
        assertEquals("热歌", home.sectionTitleFor("song:hot"))
    }

    @Test fun extraProviderHomeSectionTargetsRoundTrip() {
        assertEquals(HomeSectionTarget.SODA, homeSectionTargetForProvider(PROVIDER_SODA))
        assertEquals(HomeSectionTarget.BODIAN, homeSectionTargetForProvider(PROVIDER_BODIAN))
        assertEquals(HomeSectionTarget.KUWO, homeSectionTargetForProvider(PROVIDER_KUWO))
        assertEquals(PROVIDER_SODA, homeSectionProvider(HomeSectionTarget.SODA))
        assertEquals(PROVIDER_BODIAN, homeSectionProvider(HomeSectionTarget.BODIAN))
        assertEquals(PROVIDER_KUWO, homeSectionProvider(HomeSectionTarget.KUWO))
        assertTrue(HomeSectionTarget.SODA.isExtra)
        assertTrue(defaultHomeSectionOrder(HomeSectionTarget.SODA).isEmpty())
        assertTrue(homeSectionSupportsCoverflow(HomeSectionTarget.KUWO, "song:hot"))
        assertTrue(homeSectionSupportsCoverflow(HomeSectionTarget.BODIAN, "playlist:pl"))
    }

    @Test fun sodaOfficialScanUrlKeepsServerQrIndexUrlUntouched() {
        val official = "https://bff-pc.qishui.com/ucenter_web/app/sdk-next?device_platform=PC&next_url=https%3A%2F%2Fapi.qishui.com&qr_source_aid=386088&token=abc123_lf&uc_sdk=scan-auth"
        val result = ExtraMusicApi.sodaOfficialScanUrl(official)
        assertEquals(official, result)
        assertTrue(!result.contains("light/invoke/scan_login"))
    }

    @Test fun sodaQrHintExtractsReadableCopywriting() {
        val raw = """{"desc":"为保障账号安全，请使用[color=red]「抖音 APP」[/color]扫码验证","page_title":"扫码验证"}"""
        val hint = ExtraMusicApi.parseSodaQrHint(raw)
        assertEquals("为保障账号安全，请使用「抖音 APP」扫码验证", hint)
        assertEquals("请使用抖音扫码", ExtraMusicApi.parseSodaQrHint("请使用抖音扫码"))
    }

    @Test fun sodaEvaluateQrResponseHarvestsSessionCookieEvenWithError7() {
        val probe = ExtraMusicApi.sodaEvaluateQrResponse(
            httpCode = 200,
            setCookies = listOf("sessionid_ss=new-session; Path=/; Domain=.qishui.com; HttpOnly"),
            location = "",
            body = """{"data":{"error_code":7,"description":"访问太频繁","status":"scanned"},"message":"error"}""",
            currentCookie = "xmst=token; xmsty=token",
            sessionBaseline = "",
        )
        assertTrue(probe.hasNewSession)
        assertEquals(7, probe.errorCode)
        assertEquals("scanned", probe.status)
        assertTrue(probe.cookie.contains("sessionid_ss=new-session"))
        assertTrue(!probe.cookie.contains("Path="))
    }

    @Test fun sodaEvaluateQrResponseKeepsNewCookiesOnRateLimitWithoutSession() {
        val probe = ExtraMusicApi.sodaEvaluateQrResponse(
            httpCode = 200,
            setCookies = listOf("odin_tt=verify-value; Path=/; Domain=.qishui.com"),
            location = "",
            body = """{"data":{"error_code":7,"description":"访问太频繁"}}""",
            currentCookie = "xmst=token",
            sessionBaseline = "",
        )
        assertTrue(!probe.hasNewSession)
        assertEquals(7, probe.errorCode)
        assertTrue(probe.cookie.contains("odin_tt=verify-value"))
    }

    @Test fun sodaEvaluateQrResponseDetectsBodySessionAndConfirmedRedirect() {
        val body = ExtraMusicApi.sodaEvaluateQrResponse(
            httpCode = 200,
            setCookies = emptyList(),
            location = "",
            body = """{"data":{"error_code":0,"status":"confirmed","session_cookie":"body-session"}}""",
            currentCookie = "xmst=token",
            sessionBaseline = "",
        )
        assertTrue(body.hasNewSession)
        assertTrue(body.cookie.contains("sessionid=body-session"))

        val redirect = ExtraMusicApi.sodaEvaluateQrResponse(
            httpCode = 200,
            setCookies = emptyList(),
            location = "",
            body = """{"data":{"status":"confirmed","redirect_url":"https://www.douyin.com/callback"}}""",
            currentCookie = "xmst=token",
            sessionBaseline = "",
        )
        assertTrue(!redirect.hasNewSession)
        assertEquals("https://www.douyin.com/callback", redirect.redirectUrl)
    }

    @Test fun sodaHasNewSessionCookieIgnoresUnchangedSession() {
        val baseline = "xmst=token; sessionid_ss=old-session"
        assertTrue(!ExtraMusicApi.sodaHasNewSessionCookie(baseline, baseline))
        assertTrue(
            ExtraMusicApi.sodaHasNewSessionCookie(
                "xmst=token; sessionid_ss=fresh-session",
                baseline,
            ),
        )
    }

    @Test fun sodaPassportQueryContainsSortedFullParamsAndMsToken() {
        val msToken = ExtraMusicApi.sodaNewMsToken()
        assertEquals(120, msToken.length)
        assertTrue(msToken.matches(Regex("[A-Za-z0-9_-]+==")))
        val query = ExtraMusicApi.sodaPassportQuery("1234567890123456", "123456789012345", msToken, "0123456789abcdef")
        val keys = query.split('&').map { it.substringBefore('=') }
        assertEquals(keys.sorted(), keys)
        assertTrue("msToken=${java.net.URLEncoder.encode(msToken, "UTF-8")}" in query)
        assertTrue("passport_jssdk_version=2.4.13" in query)
        assertTrue("p_js_v=2.4.13" in query)
        assertTrue("device_id=1234567890123456" in query)
        assertTrue("iid=123456789012345" in query)
    }

    @Test fun sodaPassportUsesOfficialLunaUaAndServerFrontierFlag() {
        assertEquals("LunaPC/3.0.0(290101097)", SODA_PASSPORT_USER_AGENT)
        val waiting = ExtraMusicApi.sodaQrPollForm("tok_123", false)
        val keys = waiting.split('&').map { it.substringBefore('=') }
        assertEquals(keys.sorted(), keys)
        assertTrue("is_frontier=false" in waiting)
        assertTrue("token=tok_123" in waiting)
        assertTrue("is_new_login=1" in waiting)
        assertTrue("is_frontier=true" in ExtraMusicApi.sodaQrPollForm("tok_123", true))
    }

    @Test fun sodaEvaluateQrResponseOnlyConfirmsServerConfirmedState() {
        // 7 号限流即使夹带新 Cookie，也不能仅凭本地 Cookie 变化提前判成功。
        val rateLimit = ExtraMusicApi.sodaEvaluateQrResponse(
            httpCode = 200,
            setCookies = listOf("sessionid=candidate-session; Path=/; Domain=.qishui.com"),
            location = "",
            body = """{"data":{"error_code":7,"description":"访问太频繁","status":"scanned"},"message":"error"}""",
            currentCookie = "xmst=token",
            sessionBaseline = "",
        )
        assertTrue(rateLimit.hasNewSession)
        assertTrue(!rateLimit.confirmed)
        assertEquals(7, rateLimit.errorCode)

        val scanned = ExtraMusicApi.sodaEvaluateQrResponse(
            httpCode = 200,
            setCookies = emptyList(),
            location = "",
            body = """{"data":{"error_code":0,"status":"scanned"}}""",
            currentCookie = "xmst=token",
            sessionBaseline = "",
        )
        assertTrue(!scanned.confirmed)
        assertEquals("scanned", scanned.status)

        val confirmedStatus = ExtraMusicApi.sodaEvaluateQrResponse(
            httpCode = 200,
            setCookies = emptyList(),
            location = "",
            body = """{"data":{"error_code":0,"status":3}}""",
            currentCookie = "xmst=token",
            sessionBaseline = "",
        )
        assertTrue(confirmedStatus.confirmed)

        val confirmedBody = ExtraMusicApi.sodaEvaluateQrResponse(
            httpCode = 200,
            setCookies = emptyList(),
            location = "",
            body = """{"data":{"error_code":0,"status":"confirmed","session_cookie":"sid=body"}}""",
            currentCookie = "xmst=token",
            sessionBaseline = "",
        )
        assertTrue(confirmedBody.confirmed)
    }

    @Test fun sodaEvaluateQrResponseEmptySessionCookieIsNotConfirmed() {
        val probe = ExtraMusicApi.sodaEvaluateQrResponse(
            httpCode = 200,
            setCookies = emptyList(),
            location = "",
            body = """{"data":{"error_code":0,"status":"scanned","session_cookie":""}}""",
            currentCookie = "xmst=token",
            sessionBaseline = "",
        )
        assertTrue(!probe.confirmed)
        assertTrue(!probe.hasNewSession)
        assertEquals("scanned", probe.status)
    }

    @Test fun sodaAudioAcceptsFullFreeTrackAndPreviewSegment() {
        val free = JSONObject("""{"status_code":0,"hasCopyright":true,"encrypt":false,"group_playable_level":"free","duration":133.594,"previewStart":0.0,"previewEnd":133.594,"url":"https://v3-luna.douyinvod.com/free.mp4"}""")
        assertEquals("https://v3-luna.douyinvod.com/free.mp4", ExtraMusicApi.sodaAudioUrlFromInfo(free))
        val preview = JSONObject("""{"status_code":0,"hasCopyright":true,"encrypt":false,"group_playable_level":"pay","duration":151.294,"previewStart":50.72,"previewEnd":110.72,"url":"//v26-dy-o.douyinvod.com/preview.mp4"}""")
        assertEquals("https://v26-dy-o.douyinvod.com/preview.mp4", ExtraMusicApi.sodaAudioUrlFromInfo(preview))
    }

    @Test fun sodaAudioRejectsEncryptedOrInvalidTracks() {
        val encrypted = JSONObject("""{"status_code":0,"hasCopyright":true,"encrypt":true,"group_playable_level":"free","duration":100.0,"previewStart":0.0,"previewEnd":100.0,"url":"https://v3-luna.douyinvod.com/x.mp4"}""")
        assertEquals(null, ExtraMusicApi.sodaAudioUrlFromInfo(encrypted))
        val noCopyright = JSONObject("""{"status_code":0,"hasCopyright":false,"encrypt":false,"duration":100.0,"url":"https://v3-luna.douyinvod.com/x.mp4"}""")
        assertEquals(null, ExtraMusicApi.sodaAudioUrlFromInfo(noCopyright))
        val badWindow = JSONObject("""{"status_code":0,"hasCopyright":true,"encrypt":false,"group_playable_level":"pay","duration":100.0,"previewStart":60.0,"previewEnd":60.0,"url":"https://v3-luna.douyinvod.com/x.mp4"}""")
        assertEquals(null, ExtraMusicApi.sodaAudioUrlFromInfo(badWindow))
    }
}
