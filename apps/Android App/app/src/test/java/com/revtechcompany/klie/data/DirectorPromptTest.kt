package com.revtechcompany.klie.data

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DirectorPromptTest {

    @Test
    fun promptCarriesCardAndRules() {
        val p = directorPrompt(
            name = "Mira",
            description = "A sarcastic starship mechanic.",
            personality = "Dry wit, loyal.",
            greeting = "Hey, watch the engines.",
            lengthDirective = "Keep replies brief."
        )
        assertTrue(p.contains("You are Mira"))
        assertTrue(p.contains("A sarcastic starship mechanic."))
        assertTrue(p.contains("Dry wit, loyal."))
        assertTrue(p.contains("Hey, watch the engines."))
        assertTrue(p.contains("Keep replies brief."))
        assertTrue(p.contains("<save_memory>"))
        assertTrue(p.contains("<save_location>"))
        assertTrue(p.contains("RELEVANT MEMORIES"))
        // No model-specific tokens leak into the template.
        assertTrue(!p.contains("<bos>") && !p.contains("<start_of_turn>"))
    }

    @Test
    fun promptSurvivesEmptyCard() {
        val p = directorPrompt("X", "", "", "", "Short.")
        assertTrue(p.contains("You are X"))
        assertTrue(p.contains("Short."))
    }

    @Test
    fun promptCarriesAppearanceCard() {
        val p = directorPrompt(
            name = "Mira",
            description = "A sarcastic starship mechanic.",
            personality = "Dry wit, loyal.",
            greeting = "Hey.",
            lengthDirective = "Keep replies brief.",
            sex = "Female",
            clothes = "Oil-stained jumpsuit",
            body = "Athletic build",
            gadgets = "Plasma wrench"
        )
        assertTrue(p.contains("Oil-stained jumpsuit"))
        assertTrue(p.contains("Athletic build"))
        assertTrue(p.contains("Plasma wrench"))
        assertTrue(p.contains("Female"))
    }

    @Test
    fun detailEnrichmentFillsEmptyListRow() {
        // List/bootstrap rows carry nulls for the card; the detail endpoint
        // returns decompressed plaintext. Enrichment must fill the blanks
        // without clobbering fields the row already has.
        val thin = KlieCharacter(id = "c1", name = "Mira", points = 10)
        val detail = buildJsonObject {
            put("description", "A sarcastic starship mechanic.")
            put("personality", "Dry wit, loyal.")
            put("clothes", "Oil-stained jumpsuit")
            put("body", "Athletic build")
            put("gadgets", "Plasma wrench")
            put("greeting", "Hey, watch the engines.")
            put("systemPrompt", "You are Mira.\nStay in character.")
        }
        val full = enrichCharacterFromDetail(thin, detail)
        assertEquals("A sarcastic starship mechanic.", full.description)
        assertEquals("Dry wit, loyal.", full.personality)
        assertEquals("Oil-stained jumpsuit", full.clothes)
        assertEquals("Athletic build", full.body)
        assertEquals("Plasma wrench", full.gadgets)
        assertEquals("Hey, watch the engines.", full.greeting)
        assertEquals("You are Mira.\nStay in character.", full.systemPrompt)
        // Untouched row data survives.
        assertEquals("c1", full.id)
        assertEquals("Mira", full.name)
        assertEquals(10, full.points)
    }

    @Test
    fun detailEnrichmentNeverBlanksExistingCard() {
        val base = KlieCharacter(id = "c1", name = "Mira", description = "Cached desc")
        val detail = buildJsonObject {
            put("name", "Mira")
        }
        val out = enrichCharacterFromDetail(base, detail)
        assertEquals("Cached desc", out.description)
    }

    @Test
    fun unclosedMemoryTagStripped() {
        val (clean, saved) = MemoryStore.extractSavedMemories(
            "In character reply here <save_memory>user has a dog"
        )
        assertTrue(saved == listOf("user has a dog"))
        assertTrue(!clean.contains("save_memory"))
        assertTrue(clean.contains("In character reply here"))
    }

    @Test
    fun strayFragmentsStripped() {
        val (clean, saved) = MemoryStore.extractSavedMemories("Reply </save_memory> done")
        assertTrue(saved.isEmpty())
        assertTrue(!clean.contains("save_memory"))
    }

    @Test
    fun closedMemoryTagExtracted() {
        val (clean, saved) = MemoryStore.extractSavedMemories(
            "Hi there <save_memory>user likes tea</save_memory> bye"
        )
        assertTrue(saved == listOf("user likes tea"))
        assertTrue(!clean.contains("save_memory"))
        assertTrue(clean.contains("Hi there") && clean.contains("bye"))
    }

    @Test
    fun locationTagParsed() {
        val (clean, saved) = MemoryStore.extractSavedLocations(
            "Nice <save_location>Title: Harbor\nDescription: foggy docks</save_location> end"
        )
        assertEquals(1, saved.size)
        assertEquals("Harbor", saved[0].first)
        assertTrue(saved[0].second.contains("foggy docks"))
        assertTrue(!clean.contains("save_location"))
    }

    @Test
    fun streamingHidesPartialTag() {
        val shown = MemoryStore.hideTagBlocks("Hello <save_memory>user has a")
        assertTrue(!shown.contains("save_memory"))
        assertTrue(shown.contains("Hello"))
    }

    @Test
    fun localContextFitsE2bWindow() {
        // E2B n_ctx is 2048: normal prompt must stay ~1500 tokens with room
        // left for generation; minimal mode (post-crash) stays tiny.
        val hist = (1..12).map {
            ChatMessageDto("user", "message number $it ".repeat(50))
        }
        val (sys, h) = capLocalContext("system ".repeat(2000), hist, minimal = false)
        assertTrue(sys.length <= 4100)
        assertTrue(h.size <= 6)
        val (sysMin, hMin) = capLocalContext("system ".repeat(2000), hist, minimal = true)
        assertTrue(sysMin.length <= 1600)
        assertTrue(hMin.size <= 1)
    }

    @Test
    fun midTierWindowStaysSmaller() {
        val hist = (1..12).map {
            ChatMessageDto("user", "message number $it ".repeat(50))
        }
        val (sys, h) = capLocalContext("system ".repeat(2000), hist, minimal = false, nCtx = 1536)
        assertTrue(sys.length <= 3100)
        assertTrue(h.size <= 6)
        val b = llamaBudgets(1536)
        assertTrue(b.outCap >= 192)
        assertTrue(b.sysCap + 3 * b.histEach + b.userCap < 1536)
        val bFull = llamaBudgets(2048)
        assertTrue(bFull.outCap >= 192)
        assertTrue(bFull.sysCap + 3 * bFull.histEach + bFull.userCap < 2048)
    }

    @Test
    fun qwenRpSpecIsSane() {
        val spec = ModelDownloader.GGUF_QWEN_RP
        assertTrue(spec.file.endsWith("Q4_K_M.gguf"))
        assertEquals(2_104_934_784L, spec.bytes)
        assertTrue(spec.repo.contains("Qwen-2.5-3b-RP"))
        // Low tier is the real Nano Imp 1B GGUF, not an alias.
        val nano = ModelDownloader.GGUF_NANO_1B
        assertTrue(nano.repo.contains("Nano_Imp_1B"))
        assertTrue(nano.file.endsWith("Q4_K_M.gguf"))
    }

    @Test
    fun ggufTiersCover2017Phones() {
        // Reno 6 Pro (8/12 GB) and any >= 4 GB device: Qwen 3B RP Q4_K_M.
        assertEquals(
            ModelDownloader.GGUF_QWEN_RP.file,
            ModelDownloader.ggufSpecForRam(12.0).file
        )
        assertEquals(
            ModelDownloader.GGUF_QWEN_RP.file,
            ModelDownloader.ggufSpecForRam(4.0).file
        )
        assertEquals(2048, ModelDownloader.ggufCtxFor(ModelDownloader.GGUF_QWEN_RP))
        // < 4 GB (2017 2-3 GB phones): Nano 1B, the only thing that fits.
        val small = ModelDownloader.ggufSpecForRam(3.0)
        assertEquals(ModelDownloader.GGUF_NANO_1B.file, small.file)
        assertEquals(955_441_440L, small.bytes)
        assertTrue(small.repo.contains("Nano_Imp_1B"))
        assertEquals(2048, ModelDownloader.ggufCtxFor(small))
        // Headroom shrinks with the tier so old phones aren't locked out.
        assertTrue(
            ModelDownloader.ggufMinFreeBytes(small) <
                ModelDownloader.ggufMinFreeBytes(ModelDownloader.GGUF_QWEN_RP)
        )
    }
}
