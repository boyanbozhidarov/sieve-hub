# sieve-hub-classifier — Agent Guide

## Maintaining this document
This file is maintained by AI agents. Keep it up to date **automatically**, without being asked.
It covers the project in `sieve-hub-classifier-java/` and its subdirectories, except those that have their own guide
(see *Where to write*).

### When to update
Update this file in the same task, right after any of these happens:
- you debugged something that took several attempts, or reading the code corrected a wrong assumption;
- you traced a flow across 3+ files, or ran commands, to find out how something works;
- you discovered a non-standard command, convention, invariant, or the reason behind a decision;
- you read an entry here that contradicts the code — fix or delete it now.

### What to add — every test must pass
1. **One-step test:** an agent that does not yet know which file matters would NOT find it with one
   search or by reading the one obvious file (manifest, compose file, README). Otherwise do not add it.
2. **Evidence test:** the entry names the file(s) or command it comes from (`path/to/file`).
   No pointer → no entry.
3. **Budget:** this file stays under **120 lines**. If adding would exceed it, first trim or move
   entries — never add on top.

Do not add: anything evident from names or signatures, standard framework behavior, README content,
restated code, volatile details (line numbers, counts, temporary state). Keep entries to 1–2 lines,
pointers instead of copied code.

- Bad: "Services live in `src/services/`." — evident from the tree.
- Bad: "Run `npm test` to run the tests." — one search in `package.json`.
- Good: "`npm test` needs the DB container up (`make db`); otherwise tests hang ~2 min without
  output — see `jest.setup.ts`."

### Where to write
This file is part of a network of agent guides (root: `../CLAUDE.md`).
- **Pointer test:** if every `path/...` pointer of an entry lies inside one subproject that has a
  guide, the entry belongs in that guide — never here. Knowledge that names two or more subprojects
  (contracts between them, end-to-end flows, shared config, root-level build/compose/CI, repo-wide
  conventions) goes into the root guide. If unsure, write to the subproject guide.
- A subproject-specific item whose subproject has no guide goes under `### <path>/` in
  `## Overview` of the nearest parent guide; suggest creating a guide for it once it grows.
- An entry in the wrong file is moved, never duplicated.
- Personal or machine-specific facts never go here — see *Public files* in the root guide.
- When a guide is added or removed, or its scope changes, update its row in the `## Subprojects`
  table of its nearest parent guide.

## Parent guide
Cross-cutting knowledge lives in [../CLAUDE.md](../CLAUDE.md). Depending on the host it may
already be in your context; if it is not, **read it before tasks that touch other subprojects or
shared contracts**. Do not inline or import it (e.g. Claude Code `@path`).

## Overview
Paths below: `M` = `src/main/java/com/sievehub/classifier`, `T` = `src/test/java/com/sievehub/classifier`.

- Jackson 3 (`tools.jackson.*`) in our code (`M/llm/PromptRenderer.java`, `M/llm/BatchVerdictValidator.java`),
  but LangChain4j parses typed answers with its own Jackson 2.
- Qwen thinks unless `enable_thinking=false` is sent as a custom parameter (`M/config/ClassifierConfiguration.java`).
- No dependency on `sieve-hub-client-isolation-java`: the one-client-per-batch rule is enforced
  locally (`requireSingleClient` → `MixedClientBatchException` in `M/service/EmailClassificationService.java`).

## Build, run & test
- Default `mvn verify` has no network: surefire excludes `@Tag("llm")` (`pom.xml`).
  `mvn verify -Pllm` (key from `../.env`) runs only the real-model suite against `SIEVE_LLM_BASE_URL`
  (`T/llm/LlmClassificationSuiteTest.java`): corpus `src/test/resources/corpus/*.yaml` (name =
  messageId; any listed `expect.categories/priorities` value accepted; first category decides
  importance), shuffled with seed 42.
- `ClassifierProperties` has no Java defaults and is `@Validated`; even the context test needs
  `sieve.classifier.llm.api-key` (`T/SieveHubClassifierApplicationTest.java`).
- Unit tests wire the graph by hand (no Spring). `T/support/ScriptedChatModel.java` replays queued
  replies in order and throws `AssertionError` when the script runs out — script one reply per model
  round-trip, **including** the reply that ends the tool phase and the one after the last tool result.
  It must declare `RESPONSE_FORMAT_JSON_SCHEMA`, otherwise AI Services send no `response_format`.
  Fixed clock 2026-11-27 in `T/support/TestData.java`.

## Architecture & key flows
1. Rules (`M/rules/*`, run by `EmailClassificationService.classify`): `Skip` → skipped, `Hint` text
   collected. Rule order is Spring injection order — not pinned.
2. Chunk by `batch-size`; `ClassificationBatch.of` assigns opaque ids `m1..mN`, valid only in that batch.
3. `M/llm/PromptRenderer.java` renders the system prompt and one JSON array wrapped in a single
   `<untrusted_email_data>` envelope.
4. `M/llm/LlmBatchClassifier.java` builds two AI Services per batch around one `MessageWindowChatMemory`.
   Tool phase (`BodyReadingAssistant`): `@Tool read_body` (`BatchBodyReader`); calls over the limit get
   `LIMIT_REACHED`, `maxSequentialToolsInvocations` (round trips, = limit + 2) is the hard stop. Its closing
   text stays in memory. Skipped when `max-tool-calls` is 0.
5. Verdict phase (`VerdictAssistant`): no tools, return type `BatchVerdictAnswer` → strict JSON schema.
6. `BatchVerdictGuardrail` (output guardrail) runs `BatchVerdictValidator.check`; errors **or** missing ids
   on attempt 1 → one reprompt. Attempt 2 with errors → fatal → `InvalidModelOutputException` → batch
   pending `INVALID_OUTPUT`; only missing ids → those pending `MISSING_VERDICT`. Any other failure
   (provider, tool limit, unexpected tool exception) → `ModelCallException` → pending `MODEL_ERROR`.
7. Every input ends in exactly one of classified / skipped / pending (`M/model/dto/ClassificationOutcome.java`).

## Conventions & invariants
- Priority `NONE` ⇔ category `NOT_IMPORTANT`: enforced in the constructor of `M/model/dto/Classification.java`
  and per item by `M/llm/BatchVerdictValidator.java`.
- Duplicate verdict id drops both items; only the retry answer's verdicts are used, so a retry must be
  complete. Unknown ids are sanitized (`[A-Za-z0-9_-]`, ≤ 20 chars) before being echoed to the model,
  so no mail content leaks into error text (`M/llm/BatchVerdictValidator.java`). Error texts go only into the
  reprompt; logs and `InvalidModelOutputException` carry `VerdictErrorEnum` counts (`VerdictCheck.errorCounts`).
- `read_body` returns only current-batch items; every call, even with malformed arguments
  (`toolArgumentsErrorHandler`), counts toward the limit; invented tool names do not (`M/llm/BatchBodyReader.java`).
- Mail content goes to AI Services only as `TextContent`: a single `String` argument or `@UserMessage` is a
  prompt template, so `{{…}}` in an e-mail would be substituted (`classify_doesNotTreatMailContentAsPromptTemplate`).
- `OutputGuardrailsConfig.maxRetries` counts attempts, not retries (`MAX_ATTEMPTS = 2` in
  `M/llm/BatchVerdictGuardrail.java`).
- `UntrustedContent.clean` order matters: strip Cc/Cf (except `\n`, `\t`) → neutralize envelope
  markers → truncate. Reordering lets stripped characters rebuild a marker (`M/llm/UntrustedContent.java`).
- Prompt placeholders (`{{today}}`, `{{criteria}}`, `{{handles}}`, `{{work_signals}}`,
  `{{personal_criteria}}`) are substituted in one pass; unknown placeholder → `IllegalStateException`;
  `prompts/criteria.md` is injected verbatim — no placeholders inside it (`M/llm/PromptRenderer.java`).
- Request/response logging of the `ChatModel` is off on purpose (mail content) —
  `M/config/ClassifierConfiguration.java`. Keep it off. Per-call model/tokens/cost/latency come from the
  `ChatModelListener` `M/llm/LlmCallLogger.java` (DEBUG; not invoked by `ScriptedChatModel`); cost uses
  `sieve.classifier.llm.price` (USD per million tokens, defaults in `application.yml` must follow the model).

## Temporary — fix at the right implementation stage, then delete this section
- Profile values (`M/model/dto/ClassificationProfile.java`) go into the system prompt without the untrusted
  envelope — personal criteria are only `clean`ed, handles/work signals only length-capped.
- `DecidedByEnum.RULE` is currently unused: rules never produce a verdict (`M/service/EmailClassificationService.java`).
