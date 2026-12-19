/*
 * SPDX-FileCopyrightText: 2015 - 2025 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.zhis.zime.ime.bar

import io.github.zhis.zime.ime.bar.InputBarStateMachine.BooleanKey.CandidateEmpty
import io.github.zhis.zime.ime.bar.InputBarStateMachine.State.Always
import io.github.zhis.zime.ime.bar.InputBarStateMachine.State.Candidate
import io.github.zhis.zime.ime.bar.InputBarStateMachine.State.Tab
import io.github.zhis.zime.util.BuildTransitionEvent
import io.github.zhis.zime.util.EventStateMachine
import io.github.zhis.zime.util.TransitionBuildBlock

object InputBarStateMachine {
    enum class State {
        Always,
        Candidate,
        Tab,
    }

    enum class BooleanKey : EventStateMachine.BooleanStateKey {
        CandidateEmpty,
    }

    enum class TransitionEvent(
        val builder: TransitionBuildBlock<State, BooleanKey>,
    ) : EventStateMachine.TransitionEvent<State, BooleanKey> by BuildTransitionEvent(builder) {
        CandidatesUpdated({
            from(Always) transitTo Candidate on (CandidateEmpty to false)
            from(Candidate) transitTo Always on (CandidateEmpty to true)
        }),
        PageWithBarShown({
            from(Always) transitTo Tab
            from(Candidate) transitTo Tab
        }),
        PageHidden({
            // candidate state has higher priority so here it goes first
            from(Tab) transitTo Candidate on (CandidateEmpty to false)
            from(Tab) transitTo Always
        }),
    }

    fun new(block: (State) -> Unit) = EventStateMachine<State, TransitionEvent, BooleanKey>(
        initialState = Always,
        externalBooleanStates =
        mutableMapOf(
            CandidateEmpty to true,
        ),
    ).apply {
        onNewStateListener = block
    }
}
