/*
 * SPDX-FileCopyrightText: 2015 - 2024 Rime community
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.zhis.zime.data.theme

import io.github.zhis.zime.data.theme.model.GeneralStyle
import io.github.zhis.zime.data.theme.model.MaybeStringList
import io.github.zhis.zime.util.yamlMapOf
import io.github.zhis.zime.util.yamlScalarOf
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.SerializationException

/**
 * GeneralStyle decode baseline: field-level values from the built-in theme
 * (golden values taken from the file itself), and graceful fallback to defaults
 * for malformed values (empty / wrong types / unknown enums) in incorrect.yaml.
 */
class GeneralStyleTest :
    BehaviorSpec({
        Given("the built-in tongwenfeng.trime.yaml") {
            val theme = ThemeTestSupport.decodeBuiltinTheme("tongwenfeng.trime.yaml")

            When("its style section is decoded") {
                val style = theme.style

                Then("plain scalar values from the file are preserved") {
                    style.autoCaps shouldBe false
                    style.candidatePadding shouldBe 5
                    style.candidateSpacing shouldBe 0f
                    style.candidateTextSize shouldBe 18f
                    style.candidateTextVerticalBias shouldBe 1f
                    style.candidateViewHeight shouldBe 28
                    style.commentHeight shouldBe 12
                    style.commentPosition shouldBe GeneralStyle.CommentPosition.RIGHT
                    style.commentTextSize shouldBe 10f
                    style.horizontalGap shouldBe 4
                    style.keyHeight shouldBe 48
                    style.keyLongTextSize shouldBe 16f
                    style.keyTextBold shouldBe true
                    style.keyTextSize shouldBe 22f
                    style.keyWidth shouldBe 10f
                    style.labelTextSize shouldBe 22f
                    style.keyboardHeight shouldBe 250
                    style.keyboardHeightLand shouldBe 200
                    style.keyboardPadding shouldBe 4
                    style.keyboardPaddingLand shouldBe 4
                }

                Then("fonts declared as a single scalar decode to a single element") {
                    style.candidateFont shouldBe MaybeStringList.Scalar("han.ttf")
                    style.keyFont shouldBe MaybeStringList.Scalar("symbol.ttf")
                }

                Then("theme header is decoded") {
                    theme.name shouldBe "标准"
                }
            }
        }

        Given("a style whose fonts are written in the other supported shapes") {
            val nullFont = ThemeTestSupport.yaml.decodeFromYamlNode<GeneralStyle>(
                ThemeTestSupport.yaml.parseToYamlNode("candidate_font:\n"),
            )
            val listFont = ThemeTestSupport.yaml.decodeFromYamlNode<GeneralStyle>(
                ThemeTestSupport.yaml.parseToYamlNode("candidate_font: [a.ttf, b.ttf]\n"),
            )

            Then("a font without a value decodes to no font instead of failing") {
                nullFont.candidateFont shouldBe MaybeStringList.Empty
            }

            Then("a font declared as a list decodes to a sequence") {
                listFont.candidateFont shouldBe MaybeStringList.Sequence(listOf("a.ttf", "b.ttf"))
            }
        }

        Given("a theme with empty/incorrect style values") {
            Then("malformed values raise serialization exception") {
                shouldThrow<SerializationException> {
                    ThemeTestSupport.decodeThemeFile("src/test/assets/incorrect.yaml")
                }
            }
        }

        Given("a style with one explicit key") {
            val style =
                ThemeTestSupport.yaml.decodeFromYamlNode<GeneralStyle>(
                    yamlMapOf(
                        "candidate_text_size" to yamlScalarOf("20"),
                    ),
                )

            Then("only that field is filled; the rest keep their defaults") {
                style.candidateTextSize shouldBe 20f
                style.keyHeight shouldBe 0
            }
        }
    })
