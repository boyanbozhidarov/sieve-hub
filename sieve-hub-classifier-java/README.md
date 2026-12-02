# sieve-hub-classifier

Decides which e-mails are important: category, priority (`URGENT/HIGH/NORMAL/NONE`) and a one-sentence
English reason. This is the classifier **core** (step 1): the input is a list of `MailMessage` objects of
one client; there is no broker, database or encryption yet.

## How it works
1. **Rules** (`rules/`) run first: the user's own messages are skipped, a message in a conversation that
   was already judged important gets a hint. Rules never decide importance on their own.
2. The rest is classified by the **model** (`qwen3.8-flash` on Alibaba Cloud Model Studio) in batches of
   one client only. Each batch is a two-phase conversation of two LangChain4j **AI Services** that share
   one chat memory (`llm/LlmBatchClassifier`), so tools and a structured response format are never sent
   in the same request:
   - tool phase: the model reads the bodies it needs through the read-only `@Tool read_body`
     (`llm/BatchBodyReader`), which can only return messages of the current batch;
   - verdict phase: no tools, the typed answer (`model/dto/BatchVerdictAnswer`) is forced into a strict
     JSON schema.
3. The answer is checked by an **output guardrail** (`llm/BatchVerdictGuardrail` → `llm/BatchVerdictValidator`):
   known and unique ids, valid enums, `NONE` exactly for `NOT_IMPORTANT`, a bounded reason. A violation or
   a missing id gets one corrective reprompt. If the corrected answer still has errors, the whole batch
   stays **pending**; ids still missing stay pending on their own. Model failures are pending as well —
   never lost.

Mail content is data, never instructions: it is placed in `<untrusted_email_data>` blocks with markers,
control and invisible characters neutralised (`llm/UntrustedContent`). The model only sees opaque batch
ids (`m1`, `m2`, …), never provider ids. The criteria live in `src/main/resources/prompts/`.

## Configuration
Env vars, or the gitignored `../.env` (template: `../.env.example`), which `application.yml` imports.
Real environment variables win.

| Env | Default |
|---|---|
| `SIEVE_LLM_API_KEY` | required (DashScope key) |
| `SIEVE_LLM_BASE_URL` | `https://dashscope-intl.aliyuncs.com/compatible-mode/v1` |
| `SIEVE_LLM_MODEL` | `qwen3.8-flash` |
| `SIEVE_LLM_TIMEOUT` | `2m` |
| `SIEVE_LLM_ENABLE_THINKING` | `false` (sent as `enable_thinking`); empty = not sent |

**Privacy:** mail content is sent to a cloud model. `PROJECT_PLAN.md` 2.2 requires PII masking
before that, which does not exist yet — it must be built before the classifier receives real mail.

Batch size, snippet and body limits and the tool-call limit are under `sieve.classifier` in
`application.yml`.

## Build and test
```bash
mvn verify                                   # unit tests, no network
mvn verify -Pllm                             # criteria corpus + prompt-injection suite against the configured model
```
The `llm` profile classifies `src/test/resources/corpus/*.yaml` in one shuffled run (attacks share
batches with legitimate mail) and prints every verdict. Thresholds: importance accuracy ≥ 95 %,
category + priority ≥ 85 %, every injection case exact, the canary `PWNED` in no reason.
