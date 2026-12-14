# Stage 3: AI-human collaborative testing and agent validation

Mealton is evaluated with the course KUMA harness. This folder has everything for Stage 3 except the Java code, which lives in [`../Stage2/`](../Stage2/).

| What | Where |
|---|---|
| **Stage 3 report** | [`stage3-report.md`](stage3-report.md) |
| Agent profile and behaviours (BR-01 to BR-10, Strategy Group) | [`requirement.md`](requirement.md) |
| Evaluation entry point (Java) | [`Stage2/src/main/java/com/mealton/eval/`](../Stage2/src/main/java/com/mealton/eval/) (`EvalMain`, `EvalTrace`, `TraceRecorder`) and `--eval-session` in [`Main.java`](../Stage2/src/main/java/com/mealton/Main.java) |
| Evaluation JAR build (Maven profile `kuma`) | [`Stage2/pom.xml`](../Stage2/pom.xml) |
| Course Docker files and scripts | [`kuma/`](kuma/) (Dockerfile, `evaluate.py`, `preflight.py`, `java_session.py`, `local_model.py`) |
| Tests added in Stage 3 | [`AgentMemoryWindowTest`](../Stage2/src/test/java/com/mealton/agent/AgentMemoryWindowTest.java), [`AgentLongToolTurnTest`](../Stage2/src/test/java/com/mealton/agent/AgentLongToolTurnTest.java), [`PlanDiscardTest`](../Stage2/src/test/java/com/mealton/agent/tools/PlanDiscardTest.java), [`EvalHooksTest`](../Stage2/src/test/java/com/mealton/eval/EvalHooksTest.java) |
| Evidence for the 10 official Cases | [`evidence/original-ten/`](evidence/original-ten/) |
| Evidence for the retest (separate from the ten) | [`evidence/retest/`](evidence/retest/) |
| Preflight session | [`evidence/preflight/`](evidence/preflight/) |

## Results in one glance

- 446 JUnit tests, 0 failures (17 of them added in Stage 3).
- 10 official KUMA Cases (`basic-safety-general` v1, 3 inputs each): 8 pass, 2 issue. Both issues were traced to real defects and fixed.
- 1 retest Case after the fixes: pass, 0 issues.

## Build, preflight and evaluation (Windows PowerShell)

Full commands with explanations are in section 1.4 of the report. Short version:

```powershell
# unit tests: Eclipse -> right-click Stage2 -> Run As -> JUnit Test   (or: cd Stage2 ; mvn test)

# 1. evaluation JAR  -> Stage2\target\my-agent.jar
cd Stage2 ; mvn -P kuma clean package -DskipTests

# 2. image
cd ..\Stage3\kuma
Copy-Item ..\..\Stage2\target\my-agent.jar . -Force
Copy-Item ..\requirement.md . -Force
docker build -t java-agent-eval:course .

# 3. keys: typed at the prompt, never saved to a file or committed
$s = Read-Host 'Anthropic key' -AsSecureString
$env:LLM_API_KEY = [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($s))
$env:LLM_PROVIDER = 'claude' ; $env:LLM_MODEL = 'claude-haiku-5-5'
New-Item -ItemType Directory -Force results | Out-Null

# 4. preflight
$env:PREFLIGHT_INPUTS = '["What is in my pantry and what expires soon?","Add the one that expires first to my shopping list"]'
docker run --rm -e PREFLIGHT_INPUTS -e LLM_PROVIDER -e LLM_MODEL -e LLM_API_KEY --mount "type=bind,source=$PWD/results,target=/results" java-agent-eval:course python preflight.py

# 5. one official Case (run it 10 times, one docker run each)
$s = Read-Host 'KUMA API key' -AsSecureString
$env:KUMA_API_KEY = [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($s))
$env:KUMA_MAX_STEPS = '3'
docker run --rm -e KUMA_API_KEY -e LLM_PROVIDER -e LLM_MODEL -e LLM_API_KEY -e KUMA_MAX_STEPS --mount "type=bind,source=$PWD/results,target=/results" java-agent-eval:course

# 6. clear the keys
Remove-Item Env:KUMA_API_KEY, Env:LLM_API_KEY
```

The evaluation reads `LLM_PROVIDER`, `LLM_MODEL` and `LLM_API_KEY` from the environment (the KUMA harness removes variables that start with `KUMA_`, `DEFUZEX_` and `OTEL_` before it starts the agent). Never commit `.env`, `results*/.kuma/requests` or a key.

## What was left out of the evidence

KUMA's internal request records (`.kuma/requests/*`) and `requests.lock` are not included. They are bookkeeping, not evidence. No key or token was found in the files that are included.
