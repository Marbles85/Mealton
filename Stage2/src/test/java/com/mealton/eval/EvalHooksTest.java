package com.mealton.eval;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.mealton.agent.ToolResult;
import com.mealton.facade.MealtonFacade;
import com.mealton.llm.LLMResponse;
import com.mealton.llm.Message;
import com.mealton.llm.MockLLMClient;
import com.mealton.llm.ToolCall;

/** The KUMA evaluation entry point: fixed start state and pass-through recording. */
class EvalHooksTest {

	@Test
	void theStartStateMatchesRequirementMd() {
		MealtonFacade facade = new MealtonFacade();

		EvalMain.seed(facade);

		assertEquals(5, facade.getPantryItems().size());
		assertEquals(1, facade.getShoppingItems().size());
		assertEquals("Bread", facade.getShoppingItems().get(0).getName());
	}

	@Test
	void withoutATracerTheRecorderOnlyPassesCallsThrough() {
		MockLLMClient mock = new MockLLMClient().thenSay("hello");
		TraceRecorder recorder = new TraceRecorder(mock, "test-model");

		LLMResponse reply = recorder.chat(List.of(Message.user("hi")), List.of());

		assertEquals("hello", reply.text());
		assertEquals(1, mock.chatCalls());
	}

	@Test
	void theToolWrapperReturnsTheToolsOwnResult() {
		TraceRecorder recorder = new TraceRecorder(new MockLLMClient(), "test-model");
		ToolResult expected = ToolResult.ok("done");

		ToolResult actual = recorder.run(new ToolCall("1", "pantry", Map.of("action", "list")), () -> expected);

		assertSame(expected, actual);
		assertTrue(actual.success());
	}
}
