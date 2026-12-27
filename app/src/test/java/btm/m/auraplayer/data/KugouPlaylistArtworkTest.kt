package btm.m.auraplayer.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class KugouPlaylistArtworkTest {
    @Test fun topLevelSizableCoverReplacesSizeAndUpgradesScheme() {
        val item = JSONObject().put(
            "sizable_cover",
            "http://imge.kugou.com/soft/collection/{size}/20261201/abc.jpg",
        )
        assertEquals(
            "https://imge.kugou.com/soft/collection/400/20261201/abc.jpg",
            item.kugouArtwork("sizable_cover", "imgurl", "cover"),
        )
    }

    @Test fun nestedTransParamObjectProvidesUnionCover() {
        val item = JSONObject().put(
            "trans_param",
            JSONObject().put(
                "union_cover",
                "https:\\/\\/imge.kugou.com\\/stdmusic\\/20261201\\/xyz.jpg",
            ),
        )
        assertEquals(
            "https://imge.kugou.com/stdmusic/20261201/xyz.jpg",
            item.kugouArtwork("sizable_cover", "imgurl", "cover"),
        )
    }

    @Test fun transParamSerializedAsJsonStringStillFindsUnionCover() {
        val nested = "{\"union_cover\":\"http://imge.kugou.com/union/{size}/cover.jpg\"}"
        val item = JSONObject().put("trans_param", nested)
        assertEquals(
            "https://imge.kugou.com/union/400/cover.jpg",
            item.kugouArtwork("sizable_cover", "imgurl", "cover"),
        )
    }

    @Test fun unknownNestedCoverFieldIsRecoveredByRecursiveScan() {
        val item = JSONObject().put(
            "cover_info",
            JSONObject().put(
                "normal",
                JSONObject().put("coverUrl", "http://imge.kugou.com/stdmusic/480/recovered.webp"),
            ),
        )
        assertEquals(
            "https://imge.kugou.com/stdmusic/480/recovered.webp",
            item.kugouArtwork("sizable_cover", "imgurl", "cover"),
        )
    }

    @Test fun arrayCoverCandidatesAndNonImageUrlsAreFiltered() {
        val item = JSONObject()
            .put("pic", JSONArray().put("not-a-url").put("//imge.kugou.com/stdmusic/240/a.png"))
            .put("creator_avatar", "https://imge.kugou.com/avatar/user.jpg")
        assertEquals(
            "https://imge.kugou.com/stdmusic/240/a.png",
            item.kugouArtwork("sizable_cover", "imgurl", "pic", "cover"),
        )
    }

    @Test fun missingCoverDoesNotGrabCreatorAvatar() {
        val item = JSONObject()
            .put("specialname", "默认收藏")
            .put("creator_avatar", "https://imge.kugou.com/avatar/user.jpg")
            .put("sizable_cover", "null")
        assertEquals("", item.kugouArtwork("sizable_cover", "imgurl", "cover"))
    }
}
