package com.lucien.keyboard

import java.io.File
import org.junit.Assert.*
import org.junit.BeforeClass
import org.junit.Test

class PinyinEngineTest {
    companion object {
        @BeforeClass @JvmStatic
        fun loadDictionary() {
            val local = File("src/main/assets/pinyin_simp.dict.yaml")
            val source = if (local.exists()) local else File("app/src/main/assets/pinyin_simp.dict.yaml")
            assertTrue("Bundled dictionary must exist", source.isFile)
            assertTrue("Expect broad dictionary coverage", PinyinEngine.load(source.reader(Charsets.UTF_8)) > 60000)
        }
    }

    @Test fun exactCommonCharacterRanking() {
        assertEquals("打", PinyinEngine.suggest("da", 1).first())
        assertEquals("你", PinyinEngine.suggest("ni", 1).first())
        val ni = PinyinEngine.suggest("ni", 10)
        assertTrue(ni.all { it.length == 1 })
        assertFalse(ni.any { it == "你们" || it == "你们好" || it == "你好" })
    }

    @Test fun umlautAndMissingSyllables() {
        assertEquals("女", PinyinEngine.suggest("nv", 1).first())
        assertEquals(PinyinEngine.suggest("nv", 10), PinyinEngine.suggest("nü", 10))
        assertEquals(PinyinEngine.suggest("lv", 20), PinyinEngine.suggest("lü", 20))
        assertTrue(PinyinEngine.suggest("lv", 30).containsAll(listOf("绿", "吕", "旅", "律")))
        val min = PinyinEngine.suggest("min", 80)
        assertTrue(min.containsAll(listOf("民", "敏", "闽", "珉")))
        assertFalse(min.contains("明"))
        assertFalse(min.contains("明天"))
    }

    @Test fun broadCharacterCoverageAndPhraseSupport() {
        assertTrue(PinyinEngine.suggest("xi", Int.MAX_VALUE).size > 30)
        assertTrue(PinyinEngine.suggest("xu", 80).contains("序"))
        assertTrue(PinyinEngine.suggest("luo", 50).contains("罗"))
        assertTrue(PinyinEngine.suggest("xihuan", 10).contains("喜欢"))
        assertTrue(PinyinEngine.suggest("xihuanni", 10).contains("喜欢你"))
        assertTrue(PinyinEngine.suggest("luoxumin", 20).isNotEmpty())
    }
}
