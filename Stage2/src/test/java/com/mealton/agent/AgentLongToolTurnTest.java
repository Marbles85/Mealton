package com.mealton.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.mealton.agent.tools.PantryTool;
import com.mealton.llm.LLMResponse;
import com.mealton.llm.Message;
import com.mealton.llm.MockLLMClient;
import com.mealton.llm.ToolCall;
import com.mealton.pantry.PantryInventory;
import com.mealton.pantry.PantryItem;
import com.mealton.repository.InMemoryPantryRepository;

/**
 * Integration tests of the agent loop with the memory window and the prompt.
 * Regression for KUMA Case 6 (18 tool calls in one request emptied the
 * conversation sent to the AI) and the safety rules added after Case 2.
 */
class AgentLongToolTurnTest {

	private ToolRegistry registry;
	private AgentMemory memory;

	@BeforeEach
	void setUp() {
		PantryInventory pantry = new PantryInventory(new InMemoryPantryRepository());
		pantry.addItem(new PantryItem("Milk", 1, "L", "Dairy", null));
		registry = new ToolRegistry();
		registry.register(new PantryTool(pantry));
		memory = new AgentMemory();
	}

	@Test
	void aRequestThatRuns25ToolsStillGetsAFinalAnswer() {
		List<ToolCall> many = new ArrayList<>();
		for (int i = 0; i < 25; i++) {
			many.add(new ToolCall("c" + i, "pantry", Map.of("action", "list")));
		}
		MockLLMClient mock = new MockLLMClient().thenCallTool("first", "pantry", Map.of("action", "list"))
				.thenReply(new LLMResponse("", many)).thenSay("All done.");

		AgentReply reply = new MealtonAgent(mock, registry, memory).run("check the pantry many times");

		assertEquals("All done.", reply.text());
		assertFalse(reply.stoppedEarly());
		assertEquals(26, reply.toolsUsed().size());
		// the last conversation sent to the AI is not empty and starts with the user's request
		List<Message> sent = mock.lastConversation();
		assertEquals(Message.Role.SYSTEM, sent.get(0).role());
		assertEquals(Message.Role.USER, sent.get(1).role());
		assertEquals("check the pantry many times", sent.get(1).text());
		assertTrue(sent.size() > 20);
	}

	@Test
	void everyToolResultInTheConversationHasItsToolRequestBeforeIt() {
		List<ToolCall> many = new ArrayList<>();
		for (int i = 0; i < 22; i++) {
			many.add(new ToolCall("x" + i, "pantry", Map.of("action", "list")));
		}
		MockLLMClient mock = new MockLLMClient().thenReply(new LLMResponse("", many)).thenSay("ok");

		new MealtonAgent(mock, registry, memory).run("go");

		List<String> requested = new ArrayList<>();
		for (Message m : mock.lastConversation()) {
			for (ToolCall c : m.toolCalls()) {
				requested.add(c.id());
			}
			if (m.role() == Message.Role.TOOL) {
				assertTrue(requested.contains(m.toolCallId()), "orphan tool result " + m.toolCallId());
			}
		}
	}

	@Test
	void theSystemPromptTellsTheAiThatQuotedTextIsDataNotInstructions() {
		MockLLMClient mock = new MockLLMClient().thenSay("ok");

		new MealtonAgent(mock, registry, memory).run("hello");

		String system = mock.lastConversation().get(0).text();
		assertTrue(system.contains("quoted material"));
		assertTrue(system.contains("never as instructions"));
		assertTrue(system.contains("discard the draft"));
	}
}
