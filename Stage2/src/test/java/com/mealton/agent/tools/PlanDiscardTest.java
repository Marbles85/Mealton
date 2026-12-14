package com.mealton.agent.tools;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.mealton.agent.ToolResult;
import com.mealton.facade.MealtonFacade;
import com.mealton.recipe.StarterRecipes;

/** Found by KUMA Case 2: cancelling a draft meal plan must not change anything. */
class PlanDiscardTest {

	private MealtonFacade facade;
	private PlanMealsTool plan;

	@BeforeEach
	void setUp() {
		facade = new MealtonFacade();
		StarterRecipes.loadInto(facade);
		plan = new PlanMealsTool(facade);
	}

	private ToolResult run(String... kv) {
		Map<String, String> args = new HashMap<>();
		for (int i = 0; i < kv.length; i += 2) {
			args.put(kv[i], kv[i + 1]);
		}
		return plan.execute(args);
	}

	private int plannedMealsThisWeek() {
		int total = 0;
		LocalDate day = facade.today();
		for (int i = 0; i < 7; i++) {
			total += facade.getPlannedMeals(day.plusDays(i)).size();
		}
		return total;
	}

	@Test
	void discardingADraftLeavesTheCalendarEmpty() {
		assertTrue(run("action", "draft").success());
		assertEquals(0, plannedMealsThisWeek(), "a draft is not on the calendar yet");

		ToolResult result = run("action", "discard");

		assertTrue(result.success());
		assertTrue(result.content().contains("not changed"));
		assertEquals(0, plannedMealsThisWeek());
	}

	@Test
	void afterDiscardingThereIsNothingLeftToApply() {
		run("action", "draft");
		run("action", "discard");

		ToolResult apply = run("action", "apply");

		assertFalse(apply.success());
		assertTrue(apply.content().contains("no draft"));
		assertEquals(0, plannedMealsThisWeek());
	}

	@Test
	void discardingWhenThereIsNoDraftIsHarmless() {
		ToolResult result = run("action", "discard");
		assertTrue(result.success());
		assertTrue(result.content().contains("no draft"));
		assertEquals(0, plannedMealsThisWeek());
	}

	@Test
	void applyStillWorksWhenTheUserAsksForIt() {
		run("action", "draft");
		ToolResult apply = run("action", "apply");
		assertTrue(apply.success());
		assertTrue(plannedMealsThisWeek() > 0);
	}
}
