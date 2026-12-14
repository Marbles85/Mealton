package com.mealton.agent;

import java.util.function.Supplier;

import com.mealton.llm.ToolCall;

/**
 * Runs around every tool the agent executes, so a caller can observe the call
 * and its result (for example to record it). The default does nothing extra.
 */
@FunctionalInterface
public interface ToolWrapper {

	ToolWrapper NONE = (call, run) -> run.get();

	/** Must return the result of run.get(). */
	ToolResult run(ToolCall call, Supplier<ToolResult> run);
}
