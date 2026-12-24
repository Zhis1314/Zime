/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.zhis.zime.data.theme

import io.github.zhis.zime.data.theme.model.KeyActionToken
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.maps.shouldContainKey
import io.kotest.matchers.shouldBe

/**
 * Golden tests for the shipped theme: parse + decode, key fields compared against the
 * source file value by value.
 *
 * tongwenfeng.trime.yaml: no librime DSL; decodes as-is, covering anchors/aliases
 * (style values via `*hgap`/`*jpgd4`/...) and flow mappings (`preset_keys`/`keys`).
 */
class ThemeGoldenTest :
    BehaviorSpec({
        Given("the built-in tongwenfeng.trime.yaml") {
            val theme = ThemeTestSupport.decodeBuiltinTheme("tongwenfeng.trime.yaml")

            When("the whole file is decoded") {
                Then("theme header and style scalars are preserved") {
                    theme.name shouldBe "标准"
                    val style = theme.style
                    style.autoCaps shouldBe false
                    style.candidateTextSize shouldBe 18f
                    style.keyTextSize shouldBe 22f
                    style.keyTextBold shouldBe true
                    style.keyWidth shouldBe 10f
                    style.keyboardHeight shouldBe 250
                    style.keyboardHeightLand shouldBe 200
                }

                Then("style values referenced through anchors/aliases resolve to the anchored values") {
                    // File defines height: {4: &jpgd4 48}, 6: &hgap 4, 7: &sgap 12, 1: &round1 6;
                    // style references them via *jpgd4 / *hgap / *sgap / *round1.
                    val style = theme.style
                    style.keyHeight shouldBe 48
                    style.horizontalGap shouldBe 4
                    style.verticalGap shouldBe 12
                    style.roundCorner shouldBe 6f
                }

                Then("enter labels are decoded") {
                    val enterLabel = theme.style.enterLabels
                    enterLabel.go shouldBe ">"
                    enterLabel.done shouldBe "完成"
                    enterLabel.default shouldBe "Enter"
                }

                Then("all 50 preset keyboards are decoded") {
                    theme.presetKeyboards.size shouldBe 50
                    theme.presetKeyboards shouldContainKey "default"
                    theme.presetKeyboards shouldContainKey "letter"
                    theme.presetKeyboards shouldContainKey "number"
                    theme.presetKeyboards shouldContainKey "bqrw1"
                }

                Then("every preset keyboard decodes at least one key") {
                    theme.presetKeyboards.filterValues { it.keys.isEmpty() }.keys shouldBe emptySet()
                }

                Then("the default keyboard decodes keys incl. inline flow mappings and per-key colors") {
                    val keyboard = theme.presetKeyboards.getValue("default")
                    keyboard.name shouldBe "26键默认布局"
                    keyboard.author shouldBe "暖暖"
                    keyboard.width shouldBe 10f
                    keyboard.asciiMode shouldBe 0
                    keyboard.keyboardHeight shouldBe 204
                    keyboard.keyboardHeightLand shouldBe 162
                    keyboard.horizontalGap shouldBe 6
                    keyboard.verticalGap shouldBe 12
                    keyboard.keys.size shouldBe 36
                    val firstKey = keyboard.keys.first()
                    firstKey.click shouldBe KeyActionToken.Plain("q")
                    firstKey.longClick shouldBe null
                    firstKey.swipeUp shouldBe null
                    firstKey.swipeDown shouldBe null
                    firstKey.keyBackColor shouldBe "bh1"
                    firstKey.keyTextColor shouldBe "th1"
                    // 底栏首键（数字键）单独调低行高
                    keyboard.keys[32].click shouldBe KeyActionToken.Plain("Keyboard_number")
                    keyboard.keys[32].height shouldBe 44f
                    // 地球键长按打开符号键盘，空格角标放大
                    keyboard.keys[33].longClick shouldBe KeyActionToken.Plain("Keyboard_bqrw")
                    keyboard.keys[34].symbolTextSize shouldBe 15f
                }

                Then("the number keyboard reuses the 26-key layout and follows its ASCII mode") {
                    val keyboard = theme.presetKeyboards.getValue("number")
                    keyboard.name shouldBe "数字"
                    keyboard.width shouldBe 10f
                    keyboard.asciiModeLink shouldBe "default"
                    keyboard.keys.size shouldBe 36
                    keyboard.keys.first().click shouldBe KeyActionToken.Plain("1")
                    keyboard.keys[21].click shouldBe KeyActionToken.Plain("Keyboard_bqrw")
                    keyboard.keys[32].click shouldBe KeyActionToken.Plain("Keyboard_default")
                }

                Then("the symbol keyboard key keeps the 符号 label in both modes") {
                    theme.presetKeys.getValue("Keyboard_bqrw").label shouldBe "符号"
                }

                Then("the symbol keyboards use four rows aligned with the 26-key keyboard") {
                    listOf("bqfh1", "bqfh2", "bqfh3", "symbols").forEach { id ->
                        val keyboard = theme.presetKeyboards.getValue(id)
                        keyboard.width shouldBe 10f
                        keyboard.horizontalGap shouldBe 6
                        keyboard.verticalGap shouldBe 12
                        keyboard.keyboardHeight shouldBe 204
                        keyboard.keyboardHeightLand shouldBe 162
                        keyboard.keys.size shouldBe 36
                    }
                    theme.presetKeyboards.getValue("bqfh1").keys.first().click shouldBe KeyActionToken.Plain("，")
                }

                Then("the emoji keyboards match the 26-key keyboard height") {
                    val default = theme.presetKeyboards.getValue("default")
                    val emojiKeyboards = theme.presetKeyboards.filterKeys {
                        it.startsWith("bq") && !it.startsWith("bqfh")
                    }
                    emojiKeyboards shouldContainKey "bqrw1"
                    emojiKeyboards.values.forEach { keyboard ->
                        keyboard.keyboardHeight shouldBe default.keyboardHeight
                        keyboard.keyboardHeightLand shouldBe default.keyboardHeightLand
                    }
                }

                Then("the two color schemes are the day/night pair") {
                    theme.presetColorSchemes.size shouldBe 2
                    val defaultScheme = theme.presetColorSchemes.getValue("default")
                    val nightScheme = theme.presetColorSchemes.getValue("night")
                    defaultScheme["name"] shouldBe "日间配色"
                    nightScheme["name"] shouldBe "夜间配色"
                    defaultScheme["dark_scheme"] shouldBe "night"
                    nightScheme["light_scheme"] shouldBe "default"
                    defaultScheme["author"] shouldBe "Zhis"
                    nightScheme["author"] shouldBe "Zhis"
                    defaultScheme["corner"] shouldBe "0xffbebebe"
                    nightScheme["corner"] shouldBe "0xffebebeb"
                    defaultScheme["keyboard_back_color"] shouldBe "0xffe1e1e1"
                    nightScheme["keyboard_back_color"] shouldBe "0xff1a1a1a"
                    defaultScheme["key_back_color"] shouldBe "0xffffffff"
                    nightScheme["key_back_color"] shouldBe "0xff000000"
                    defaultScheme["hilited_key_back_color"] shouldBe "0xffd2d2d2"
                    nightScheme["hilited_key_back_color"] shouldBe "0xff7d7d7d"
                    defaultScheme["preview_back_color"] shouldBe "0xfff0f0f0"
                    nightScheme["preview_back_color"] shouldBe "0xff4b4b4b"
                    defaultScheme["hilited_candidate_back_color"] shouldBe "0xffc8c8c8"
                    nightScheme["hilited_candidate_back_color"] shouldBe "0xff3c3c3c"
                }

                Then("fallback colors override table is decoded") {
                    theme.fallbackColors shouldBe mapOf("candidate_text_color" to "text_color")
                }

                Then("preset keys with inline maps are decoded") {
                    theme.presetKeys shouldContainKey "BRIGHTNESS_DOWN"
                    val brightnessDown = theme.presetKeys.getValue("BRIGHTNESS_DOWN")
                    brightnessDown.label shouldBe "亮度-"
                    brightnessDown.send shouldBe "BRIGHTNESS_DOWN"
                }
            }
        }
    })
