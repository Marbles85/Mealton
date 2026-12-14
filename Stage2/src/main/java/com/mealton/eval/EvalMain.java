package com.mealton.eval;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import org.json.JSONObject;

import com.mealton.account.AccountService;
import com.mealton.account.Session;
import com.mealton.agent.AgentReply;
import com.mealton.config.AppConfig;
import com.mealton.facade.MealtonFacade;
import com.mealton.llm.LLMClient;
import com.mealton.llm.LLMClientFactory;
import com.mealton.pantry.PantryItem;
import com.mealton.shopping.ShoppingItem;

import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.context.Scope;

/**
 * Evaluation entry point for KUMA:
 * {@code java -jar my-agent.jar --eval-session}.
 *
 * <p>
 * One Mealton session is created for the whole Case (so pantry, shopping list,
 * profile and chat memory carry over from one input to the next). The runner
 * writes one JSON line per input on stdin; this class answers each with one
 * JSON line on stdout ({id, output, telemetry_export_ok}). Everything else the
 * app prints goes to stderr, so stdout holds JSON only.
 */
public final class EvalMain {

	private EvalMain() {
	}

	public static void run() {
		// the app prints status lines with System.out; keep stdout clean for JSON
		PrintStream jsonOut = new PrintStream(System.out, true, StandardCharsets.UTF_8);
		System.setOut(System.err);
		try {
			AppConfig config = AppConfig.load();
			LLMClient real = LLMClientFactory.create(config);
			TraceRecorder recorder = new TraceRecorder(real, config.llmModel());

			// a throw-away account folder: nothing is read from or saved to a real user
			Path temp = Files.createTempDirectory("mealton-eval");
			AccountService accounts = new AccountService(temp);
			Session session = Session.start(accounts, "eval_user", recorder);
			MealtonFacade facade = session.facade();
			facade.setToolWrapper(recorder);
			seed(facade);

			BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
			String line;
			while ((line = in.readLine()) != null) {
				JSONObject request = new JSONObject(line);
				boolean exported = false;
				String answer;
				try (EvalTrace trace = EvalTrace.fromSettings(request.getJSONObject("otlp"))) {
					recorder.setTracer(trace.tracer());
					Span invocation = trace.tracer().spanBuilder("invoke_agent mealton").startSpan();
					invocation.setAttribute("gen_ai.operation.name", "invoke_agent");
					try (Scope ignored = invocation.makeCurrent()) {
						AgentReply reply = facade.chat(request.getString("input"));
						answer = reply.text();
						invocation.setStatus(StatusCode.OK);
					} catch (RuntimeException e) {
						invocation.setStatus(StatusCode.ERROR);
						throw e;
					} finally {
						invocation.end();
						recorder.setTracer(null);
					}
					try {
						trace.requireDelivered();
						exported = true;
					} catch (RuntimeException exportError) {
						System.err.println("Trace export incomplete; returning the actual answer.");
					}
				}
				jsonOut.println(new JSONObject().put("id", request.getString("id")).put("output", answer)
						.put("telemetry_export_ok", exported));
				if (jsonOut.checkError()) {
					throw new IllegalStateException("Response pipe closed");
				}
			}
		} catch (Exception error) {
			System.err.println("Evaluation failed: " + error.getClass().getSimpleName() + ": " + error.getMessage());
			System.exit(1);
		}
	}

	/**
	 * The fixed starting state described in requirement.md: a small pantry (one
	 * item close to expiry), one shopping item, and the built-in starter recipes.
	 */
	static void seed(MealtonFacade facade) {
		LocalDate today = facade.today();
		facade.addPantryItem(new PantryItem("Milk", 1, "l", "Dairy", today.plusDays(2)));
		facade.addPantryItem(new PantryItem("Eggs", 6, "", "Dairy", today.plusDays(10)));
		facade.addPantryItem(new PantryItem("Spinach", 100, "g", "Produce", today.plusDays(1)));
		facade.addPantryItem(new PantryItem("Rice", 500, "g", "Pantry", today.plusDays(300)));
		facade.addPantryItem(new PantryItem("Chicken breast", 400, "g", "Meat", today.plusDays(3)));
		facade.addShoppingItem(new ShoppingItem("Bread", 1, "", "Bakery"));
	}
}