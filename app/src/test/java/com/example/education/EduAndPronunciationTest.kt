package com.example.education

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EduAndPronunciationTest {

    @Test
    fun beautifyInlineProse_formatsChemistryAndIons() {
        assertEquals("Water is H₂O.", EduRichFormatter.beautifyInlineProse("Water is H2O."))
        assertEquals("CO₂ + H₂O → H₂CO₃", EduRichFormatter.beautifyInlineProse("CO2 + H2O -> H2CO3"))
        assertEquals("Sulfuric acid: H₂SO₄", EduRichFormatter.beautifyInlineProse("Sulfuric acid: H2SO4"))
        assertEquals("Calcium hydroxide: Ca(OH)₂", EduRichFormatter.beautifyInlineProse("Calcium hydroxide: Ca(OH)2"))
        assertEquals("Balanced: 2H₂ + O₂ → 2H₂O", EduRichFormatter.beautifyInlineProse("Balanced: 2H2 + O2 -> 2H2O"))
        assertEquals("Ions: SO₄²⁻ and Ca²⁺", EduRichFormatter.beautifyInlineProse("Ions: SO42- and Ca2+"))
        assertEquals("Caret ion: SO₄²⁻ and Ca²⁺", EduRichFormatter.beautifyInlineProse("Caret ion: SO4^2- and Ca^2+"))
        assertEquals(
            "Combustion: 2H₂ + O₂ → 2H₂O",
            EduRichFormatter.beautifyInlineProse("Combustion: \\ce{2H2 + O2 -> 2H2O}")
        )
    }

    @Test
    fun beautifyInlineProse_formatsMathAndPreservesNonFormulas() {
        assertEquals("Energy: E = mc²", EduRichFormatter.beautifyInlineProse("Energy: E = mc^2"))
        assertEquals("Exp: eˣ⁺¹", EduRichFormatter.beautifyInlineProse("Exp: e^{x+1}"))
        assertEquals("Sub: aₙ", EduRichFormatter.beautifyInlineProse("Sub: \$a_{n}\$"))
        assertEquals("Ion: SO₄²⁻", EduRichFormatter.beautifyInlineProse("Ion: \\ce{SO4^{2-}}"))
        assertEquals("Angles: α + β = π", EduRichFormatter.beautifyInlineProse("Angles: \$\\alpha + \\beta = \\pi\$"))
        assertEquals("Speed: m/s²", EduRichFormatter.beautifyInlineProse("Speed: m/s^2"))
        assertEquals("Small: 10⁻³", EduRichFormatter.beautifyInlineProse("Small: 10^-3"))
        assertEquals("Price is \$19.99 today", EduRichFormatter.beautifyInlineProse("Price is \$19.99 today"))
        assertEquals("Export MP4 with H264 and B12 v2", EduRichFormatter.beautifyInlineProse("Export MP4 with H264 and B12 v2"))
    }

    @Test
    fun parseDisplayFormulaParts_extractsStackedFraction() {
        val raw = """$$ x = \frac{-b \pm \sqrt{b^2 - 4ac}}{2a} $$"""
        val parts = EduRichFormatter.parseDisplayFormulaParts(raw)
        assertEquals(2, parts.size)
        val first = parts[0] as EduRichFormatter.FormulaPart.Text
        val frac = parts[1] as EduRichFormatter.FormulaPart.Fraction
        assertEquals("x = ", first.value)
        assertTrue(frac.numerator.contains("±"))
        assertTrue(frac.numerator.contains("√"))
        assertEquals("2a", frac.denominator)
    }

    @Test
    fun classifyFormula_andReactionDetection() {
        assertTrue(EduRichFormatter.isStandaloneReactionLine("2H2 + O2 -> 2H2O"))
        assertTrue(EduRichFormatter.isStandaloneReactionLine("CH4 + 2O2 → CO2 + 2H2O"))
        assertFalse(EduRichFormatter.isStandaloneReactionLine("Visit https://example.com -> docs"))
        assertFalse(EduRichFormatter.isStandaloneReactionLine("هذا تفاعل كيميائي H2O -> H2 + O2"))

        assertEquals(EduRichFormatter.FormulaKind.CHEMISTRY, EduRichFormatter.classifyFormula("2H2 + O2 -> 2H2O"))
        assertEquals(EduRichFormatter.FormulaKind.CHEMISTRY, EduRichFormatter.classifyFormula("\\ce{CO2 + H2O}"))
        assertEquals(EduRichFormatter.FormulaKind.PHYSICS, EduRichFormatter.classifyFormula("E = mc^2"))
        assertEquals(EduRichFormatter.FormulaKind.MATH, EduRichFormatter.classifyFormula("a^2 + b^2 = c^2"))
    }

    @Test
    fun pronunciationDetector_handlesArabicHangulExampleAndEnglish() {
        val message = """
            تمرين سريع للتفاعل: لكي ننتقل للخطوة التالية (الحروف الساكنة)، هل يمكنك قراءة هذه الحروف البسيطة ومحاولة نطقها بصوت عالٍ؟
            • ㅏ = ؟ • ㅣ = ؟ • ㅡ = ؟
            جرب نطقها، وإذا كنت مستعداً، أخبرني لننتقل إلى الحروف الساكنة وكيف ندمجها معاً لنطق كلمات حقيقية!
        """.trimIndent()

        assertTrue(PronunciationPromptDetector.isPronunciationLine("جرب نطقها، وإذا كنت مستعداً، أخبرني"))
        assertTrue(PronunciationPromptDetector.isPronunciationLine("Try saying this word out loud"))
        assertFalse(PronunciationPromptDetector.isPronunciationLine("Water is H2O"))

        val target = PronunciationPromptDetector.extractTargetPhrase("جرب نطقها", message)
        assertTrue(target.contains("ㅏ"))
        assertTrue(target.contains("ㅣ"))
        assertTrue(target.contains("ㅡ"))
    }

    @Test
    fun pronunciationDetector_parsesJsonAndPercentFallback() {
        val json = """```json
            {"percent": 88, "feedback": "نطق رائع!"}
            ```""".trimIndent()
        val parsed = PronunciationPromptDetector.parseScoreResponse(json)
        assertNotNull(parsed)
        assertEquals(88, parsed?.percent)
        assertEquals("نطق رائع!", parsed?.feedback)

        val fallback = PronunciationPromptDetector.parseScoreResponse("Your accuracy is around 74%.")
        assertNotNull(fallback)
        assertEquals(74, fallback?.percent)

        assertNull(PronunciationPromptDetector.parseScoreResponse("no score here"))
    }
}
