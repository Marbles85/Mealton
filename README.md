# Mealton: AI Smart Recipe and Meal Planning Agent

**EECS3311 Fall 2026 course project** · _[Rebekah Uson - 221123310]_

Mealton is an AI agent that helps people decide what to eat. It plans a week of meals around allergies, calorie and macro goals and what is already in the pantry, schedules a batch-cooking prep day, suggests recipes that use up food before it spoils, and builds the shopping list. It works through a GUI and a command line, and you can ask Mealton in plain language to make changes.

## Project outline

| Stage | What it covers | Status |
|---|---|---|
| **Stage 1: Design** | Project description, feature specifications, UML diagrams, design patterns, and feature-to-design traceability | **Complete: [read the Stage 1 report](Stage1/Stage1_Report.md)** |
| Stage 2 | Coming soon | In Progress |
| **Stage 3: AI-human testing** | KUMA evaluation of the agent, JUnit tests, 10 case analyses, fixes and retest | **Complete: [read the Stage 3 report](Stage3/stage3-report.md)** |

## Stage 1 at a glance

- **Features:** 14, including AI meal planning, a prep-day planner, pantry and freshness tracking, recipe recommendations, a shopping list, and the Mealton chat agent.
- **Design patterns:** Strategy, Observer, Command, Factory Method, Adapter, Facade, Composite and State.
- **Diagrams:** class, use-case and sequence diagrams are in the [`diagrams/`](Stage1/diagrams/) folder and in the [Stage 1 report](Stage1/Stage1_Report.md).

## Stage 3 at a glance

- **Report:** [`Stage3/stage3-report.md`](Stage3/stage3-report.md) has the setup and reproduce commands, the Claude collaboration log, the tests, the ten case analyses, the fixes and the retest.
- **Evaluation entry point:** `java -jar my-agent.jar --eval-session` (code in `Stage2/src/main/java/com/mealton/eval/`, build with `mvn -P kuma clean package -DskipTests`).
- **How to build, preflight and evaluate:** [`Stage3/README.md`](Stage3/README.md)
- **Evidence for the 10 Cases and the retest:** [`Stage3/evidence/`](Stage3/evidence/)
- **Results:** 446 JUnit tests pass; KUMA Judge 8 pass and 2 issue out of 10 Cases, both issues fixed; retest passed.