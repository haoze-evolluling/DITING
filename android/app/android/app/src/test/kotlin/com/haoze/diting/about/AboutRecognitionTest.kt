package com.haoze.diting.about

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class AboutRecognitionTest {
    @Test
    fun parsesValidConfigWithDefaultsAndTrailingWhitespace() {
        val raw = """
            {
              "version": 9,
              "sponsors": [
                { "name": "alone", "avatarFileName": "alone_avatar.jpg", "count": 9999, "frame": "rainbow" },
                { "name": " 睿上源 ", "avatarFileName": "ruishangyuan_avatar.jpg" },
                { "name": "简单", "count": 4 }
              ]
            }

        """.trimIndent()
        val members = parseRecognitionMembers(raw)
        assertEquals(3, members.size)
        assertEquals(
            AboutRecognitionMember(
                name = "alone",
                avatarFileName = "alone_avatar.jpg",
                count = 9999,
                frame = "rainbow",
            ),
            members[0],
        )
        assertEquals(
            AboutRecognitionMember(
                name = "睿上源",
                avatarFileName = "ruishangyuan_avatar.jpg",
                count = 1,
                frame = null,
            ),
            members[1],
        )
        assertEquals(
            AboutRecognitionMember(
                name = "简单",
                avatarFileName = null,
                count = 4,
                frame = null,
            ),
            members[2],
        )
        assertNull(members[2].avatarFileName)
    }

    @Test
    fun acceptsEmptySponsorArray() {
        val members = parseRecognitionMembers("""{"version":1,"sponsors":[]}""")
        assertTrue(members.isEmpty())
    }

    @Test
    fun rejectsInvalidJsonAndTrailingGarbage() {
        assertFormatError("不是合法 JSON") { parseRecognitionMembers("{bad") }
        assertFormatError("应为 JSON 对象") { parseRecognitionMembers("not json") }
        assertFormatError("JSON 之后存在多余内容") {
            parseRecognitionMembers("""{"version":1,"sponsors":[]} extra""")
        }
    }

    @Test
    fun rejectsMissingVersionOrInvalidVersionType() {
        assertFormatError("缺少 version") {
            parseRecognitionMembers("""{"sponsors":[]}""")
        }
        assertFormatError("version 应为整数") {
            parseRecognitionMembers("""{"version":"9","sponsors":[]}""")
        }
        assertFormatError("version 应为整数") {
            parseRecognitionMembers("""{"version":9.5,"sponsors":[]}""")
        }
    }

    @Test
    fun rejectsMissingOrNonArraySponsors() {
        assertFormatError("缺少 sponsors") {
            parseRecognitionMembers("""{"version":9}""")
        }
        assertFormatError("sponsors 应为数组") {
            parseRecognitionMembers("""{"version":9,"sponsors":{}}""")
        }
    }

    @Test
    fun rejectsInvalidMemberEntries() {
        assertFormatError("第 1 位成员不是对象") {
            parseRecognitionMembers("""{"version":9,"sponsors":["alone"]}""")
        }
        assertFormatError("第 1 位成员缺少名字") {
            parseRecognitionMembers("""{"version":9,"sponsors":[{"count":2}]}""")
        }
        assertFormatError("第 1 位成员名字为空") {
            parseRecognitionMembers("""{"version":9,"sponsors":[{"name":"   "}]}""")
        }
        assertFormatError("成员名字重复：alone") {
            parseRecognitionMembers(
                """{"version":9,"sponsors":[{"name":"alone"},{"name":"alone"}]}""",
            )
        }
    }

    @Test
    fun rejectsInvalidAvatarNames() {
        assertFormatError("avatarFileName 应为字符串") {
            parseRecognitionMembers(
                """{"version":9,"sponsors":[{"name":"a","avatarFileName":123}]}""",
            )
        }
        assertFormatError("头像文件名不合法") {
            parseRecognitionMembers(
                """{"version":9,"sponsors":[{"name":"a","avatarFileName":"../a.jpg"}]}""",
            )
        }
        assertFormatError("头像文件名重复：a_avatar.jpg") {
            parseRecognitionMembers(
                """
                {"version":9,"sponsors":[
                  {"name":"a","avatarFileName":"a_avatar.jpg"},
                  {"name":"b","avatarFileName":"a_avatar.jpg"}
                ]}
                """.trimIndent(),
            )
        }
    }

    @Test
    fun validatesCountRangeAndFrameValues() {
        assertFormatError("count 应为整数") {
            parseRecognitionMembers(
                """{"version":9,"sponsors":[{"name":"a","count":"2"}]}""",
            )
        }
        assertFormatError("count 超出范围") {
            parseRecognitionMembers(
                """{"version":9,"sponsors":[{"name":"a","count":0}]}""",
            )
        }
        assertFormatError("count 超出范围") {
            parseRecognitionMembers(
                """{"version":9,"sponsors":[{"name":"a","count":10000}]}""",
            )
        }
        assertFormatError("frame 应为字符串") {
            parseRecognitionMembers(
                """{"version":9,"sponsors":[{"name":"a","frame":1}]}""",
            )
        }
        assertFormatError("头像框不受支持") {
            parseRecognitionMembers(
                """{"version":9,"sponsors":[{"name":"a","frame":"gold"}]}""",
            )
        }
    }

    private fun assertFormatError(detail: String, block: () -> Unit) {
        val error = assertThrows(AboutRecognitionFormatException::class.java) { block() }
        val message = error.message ?: ""
        assertTrue(
            "expected message containing [$detail], got [$message]",
            message.contains(detail),
        )
    }
}
