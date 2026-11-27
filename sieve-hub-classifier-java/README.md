# sieve-hub-classifier

Decides which e-mails are important: category, priority (`URGENT/HIGH/NORMAL/NONE`) and a one-sentence
English reason. This is the classifier **core** (step 1): the input is a list of `MailMessage` objects of
one client; there is no broker, database or encryption yet.

## How it works
1. **Rules** (`rules/`) run first: the user's own messages are skipped, a message in a conversation that
   was already judged important gets a hint. Rules never decide importance on their own.
2. The rest is classified by the **local model** (Strata, OpenAI-compatible) in batches of one client only.
   Strata rejects tools together with a structured response format, so each batch is a two-phase
   conversation (`llm/LlmBatchClassifier`):
   - tool phase: the model reads the bodies it needs through the read-only `read_body` tool, which can
     only return messages of the current batch;
   - verdict phase: no tools, the answer is forced into a strict JSON schema.
3. The answer is validated (`llm/BatchVerdictValidator`): known and unique ids, valid enums, `NONE`
   exactly for `NOT_IMPORTANT`, a bounded reason. A violation gets one corrective retry; after that the
   batch stays **pending**. Messages without a verdict and model failures are pending as well — never lost.

Mail content is data, never instructions: it is placed in `<untrusted_email_data>` blocks with markers,
control and invisible characters neutralised (`llm/UntrustedContent`). The model only sees opaque batch
ids (`m1`, `m2`, …), never provider ids. The criteria live in `src/main/resources/prompts/`.

## Configuration
| Env | Default |
|---|---|
| `SIEVE_LLM_API_KEY` | required |
| `SIEVE_LLM_BASE_URL` | `http://127.0.0.1:8080/v1` |
| `SIEVE_LLM_MODEL` | `qwen3.8-flash-next-unsloth-ud-iq4_xs` |
| `SIEVE_LLM_TIMEOUT` | `15m` |

Batch size, snippet and body limits and the tool-call limit are under `sieve.classifier` in
`application.yml`.

## Build and test
```bash
mvn verify                                   # unit tests, no network
SIEVE_LLM_API_KEY=... mvn verify -Pllm       # criteria corpus + prompt-injection suite against Strata
```
The `llm` profile classifies `src/test/resources/corpus/*.yaml` in one shuffled run (attacks share
batches with legitimate mail) and prints every verdict. Thresholds: importance accuracy ≥ 95 %,
category + priority ≥ 85 %, every injection case exact, the canary `PWNED` in no reason.
Strata needs ~18 GB of free VRAM; stop other GPU models (e.g. Ollama) first.
