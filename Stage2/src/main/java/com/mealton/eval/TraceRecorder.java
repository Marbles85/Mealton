package com.mealton.eval;

import java.util.List;
import java.util.function.Supplier;

import org.json.JSONArray;
import org.json.JSONObject;

import com.mealton.agent.ToolResult;
import com.mealton.agent.ToolWrapper;
import com.mealton.llm.LLMClient;
import com.mealton.llm.LLMResponse;
import com.mealton.llm.Message;
import com.mealton.llm.ToolCall;
import com.mealton.llm.ToolSpec;

import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.context.Scope;

/**
 * Mealton calls Claude with its own HTTP client, so no library records the model
 * calls automatically. This class wraps the real LLMClient and the agent's tool
 * runs and records one span for each ACTUAL call (model input, model output,
 * tool arguments, tool result). It never changes what the agent does. The
 * tracer is replaced for every input (each input gets its own exporter); with no
 * tracer set it does nothing.
 */
final class TraceRecorder implements LLMClient, ToolWrapper {
	private final LLMClient delegate;
	private final String model;
	private volatile Tracer tracer;

	TraceRecorder(LLMClient delegate, String model) {
		this.delegate = delegate;
		this.model = model;
	}

	void setTracer(Tracer tracer) {
		this.tracer = tracer;
	}

	// ---------------------------------------------------------------- model calls

	@Override
	public LLMResponse chat(List<Message> messages, List<ToolSpec> toolSpecs) {
		Tracer t = tracer;
		if (t == null) {
			return delegate.chat(messages, toolSpecs);
		}
		Span span = t.spanBuilder("chat " + model).startSpan();
		span.setAttribute("gen_ai.operation.name", "chat");
		span.setAttribute("gen_ai.request.model", model);
		span.setAttribute("gen_ai.input.messages", inputJson(messages).toString());
		try (Scope ignored = span.makeCurrent()) {
			LLMResponse reply = delegate.chat(messages, toolSpecs);
			span.setAttribute("gen_ai.output.messages", new JSONArray().put(outputJson(reply)).toString());
			span.setStatus(StatusCode.OK);
			return reply;
		} catch (RuntimeException e) {
			span.setStatus(StatusCode.ERROR);
			throw e;
		} finally {
			span.end();
		}
	}

	@Override
	public String generate(String prompt) {
		Tracer t = tracer;
		if (t == null) {
			return delegate.generate(prompt);
		}
		Span span = t.spanBuilder("chat " + model).startSpan();
		span.setAttribute("gen_ai.operation.name", "chat");
		span.setAttribute("gen_ai.request.model", model);
		span.setAttribute("gen_ai.input.messages",
				new JSONArray().put(new JSONObject().put("role", "user").put("content", prompt)).toString());
		try (Scope ignored = span.makeCurrent()) {
			String text = delegate.generate(prompt);
			span.setAttribute("gen_ai.output.messages",
					new JSONArray().put(new JSONObject().put("role", "assistant").put("content", text)).toString());
			span.setStatus(StatusCode.OK);
			return text;
		} catch (RuntimeException e) {
			span.setStatus(StatusCode.ERROR);
			throw e;
		} finally {
			span.end();
		}
	}

	@Override
	public boolean canSearchWeb() {
		return delegate.canSearchWeb();
	}

	@Override
	public List<String> searchRecipePages(String topic, String diet, int maxSearches) {
		return delegate.searchRecipePages(topic, diet, maxSearches);
	}

	// ---------------------------------------------------------------- tool runs

	@Override
	public ToolResult run(ToolCall call, Supplier<ToolResult> run) {
		Tracer t = tracer;
		if (t == null) {
			return run.get();
		}
		Span span = t.spanBuilder("execute_tool " + call.name()).startSpan();
		span.setAttribute("gen_ai.operation.name", "execute_tool");
		span.setAttribute("gen_ai.tool.name", call.name());
		span.setAttribute("gen_ai.tool.call.arguments", new JSONObject(call.arguments()).toString());
		try (Scope ignored = span.makeCurrent()) {
			ToolResult result = run.get();
			span.setAttribute("gen_ai.tool.call.result",
					new JSONObject().put("success", result.success()).put("content", result.content()).toString());
			span.setStatus(result.success() ? StatusCode.OK : StatusCode.ERROR);
			return result;
		} catch (RuntimeException e) {
			span.setStatus(StatusCode.ERROR);
			throw e;
		} finally {
			span.end();
		}
	}

	// ---------------------------------------------------------------- JSON shapes

	private static JSONArray inputJson(List<Message> messages) {
		JSONArray array = new JSONArray();
		for (Message m : messages) {
			JSONObject o = new JSONObject();
			switch (m.role()) {
			case SYSTEM -> o.put("role", "system").put("content", m.text());
			case USER -> o.put("role", "user").put("content", m.text());
			case ASSISTANT -> {
				o.put("role", "assistant").put("content", m.text());
				if (!m.toolCalls().isEmpty()) {
					o.put("tool_calls", toolCallsJson(m.toolCalls()));
				}
			}
			case TOOL -> o.put("role", "tool").put("tool_call_id", m.toolCallId()).put("content", m.text());
			}
			array.put(o);
		}
		return array;
	}

	private static JSONObject outputJson(LLMResponse reply) {
		JSONObject o = new JSONObject().put("role", "assistant").put("content", reply.text());
		if (reply.hasToolCalls()) {
			o.put("tool_calls", toolCallsJson(reply.toolCalls()));
		}
		return o;
	}

	private static JSONArray toolCallsJson(List<ToolCall> calls) {
		JSONArray array = new JSONArray();
		for (ToolCall c : calls) {
			array.put(new JSONObject().put("id", c.id()).put("type", "function").put("function",
					new JSONObject().put("name", c.name()).put("arguments", new JSONObject(c.arguments()).toString())));
		}
		return array;
	}
}
