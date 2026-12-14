package com.mealton.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.mealton.llm.Message;
import com.mealton.llm.ToolCall;

/**
 * AgentMemory.getRecentContext decides what the agent sends to the AI. Found by
 * KUMA Case 6: when one request used more tools than the window size, the slice
 * came back EMPTY and the AI service returned an error.
 */
class AgentMemoryWindowTest {

	private AgentMemory memory;

	@BeforeEach
	void setUp() {
		memory = new AgentMemory();
	}

	private void toolTurn(String id) {
		memory.add(Message.assistant("", List.of(new ToolCall(id, "pantry", Map.of("action", "list")))));
		memory.add(Message.toolResult(id, "Pantry (1 items)"));
	}

	@Test
	void emptyMemoryGivesAnEmptySlice() {
		assertTrue(memory.getRecentContext(20).isEmpty());
	}

	@Test
	void aShortConversationIsReturnedWhole() {
		memory.addTurn(Message.Role.USER, "hi");
		memory.addTurn(Message.Role.ASSISTANT, "hello");
		assertEquals(2, memory.getRecentContext(20).size());
	}

	@Test
	void theSliceAlwaysStartsWithAUserMessage() {
		for (int i = 0; i < 4; i++) {
			memory.addTurn(Message.Role.USER, "question " + i);
			toolTurn("t" + i);
			memory.addTurn(Message.Role.ASSISTANT, "answer " + i);
		}
		// 16 messages; a window of 5 would start in the middle of a tool exchange
		List<Message> slice = memory.getRecentContext(5);
		assertFalse(slice.isEmpty());
		assertEquals(Message.Role.USER, slice.get(0).role());
	}

	@Test
	void oneLongToolTurnIsNeverCutOrEmptied() {
		memory.addTurn(Message.Role.USER, "do everything");
		for (int i = 0; i < 25; i++) { // the turn alone is much longer than the window
			toolTurn("t" + i);
		}
		List<Message> slice = memory.getRecentContext(20);
		assertEquals(memory.size(), slice.size(), "the whole current turn is kept");
		assertEquals(Message.Role.USER, slice.get(0).role());
	}

	@Test
	void aZeroWindowStillKeepsTheCurrentRequest() {
		memory.addTurn(Message.Role.USER, "hello");
		assertEquals(1, memory.getRecentContext(0).size());
	}

	@Test
	void aNegativeWindowIsTreatedLikeZero() {
		memory.addTurn(Message.Role.USER, "hello");
		assertEquals(1, memory.getRecentContext(-5).size());
	}

	@Test
	void olderTurnsAreDroppedWhenTheNewTurnFitsTheWindow() {
		for (int i = 0; i < 6; i++) {
			memory.addTurn(Message.Role.USER, "old " + i);
			memory.addTurn(Message.Role.ASSISTANT, "old answer " + i);
		}
		memory.addTurn(Message.Role.USER, "new");
		List<Message> slice = memory.getRecentContext(4);
		assertEquals("new", slice.get(slice.size() - 1).text());
		assertTrue(slice.size() <= 4);
		assertEquals(Message.Role.USER, slice.get(0).role());
	}
}
