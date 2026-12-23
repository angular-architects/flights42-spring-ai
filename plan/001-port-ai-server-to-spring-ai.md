# 001 — Port the Flights42 AI server from Mastra (Node.js) to Spring AI

Created 2026-12-23. Sources:

- `../../flights42` (`ai-server/`, Mastra): the reference for behaviour. As for
  the .NET port: branch `AGU-hitl-solution`, plus the newer `GET /info` from
  `AGU-solution`. The guardrails are only active in `AGU-guardrails-solution`.
- `../dotnet`: the finished .NET port. It is the template for structure and
  naming, and its prompts are already adapted (Markdown files, A2UI as JSON).

## Goal

Re-implement the server side of Flights42 (`ai-server/`, Mastra + AG-UI) as a
Spring Boot application using Spring AI. The existing Angular client of
Flights42 must run against the new server **without changes**: same port
(3001), same routes, same AG-UI event shapes.

This is a teaching project: readability beats edge cases. Prefer idiomatic
Spring / Spring AI building blocks over hand-written infrastructure and keep
every file small enough to explain on a slide.

## Stack

- Java 25 (LTS), Maven via the Maven Wrapper
- Spring Boot 4.2.1, Spring MVC with virtual threads
  (`spring.threads.virtual.enabled=true`), so the code stays blocking and simple
- Spring AI 2.1.1 (`spring-ai-starter-model-openai`)
- OpenAI Responses API via `spring.ai.openai.chat.api=responses` (key from
  `secrets.properties` or `OPENAI_API_KEY`). The models reject function tools with reasoning on Chat
  Completions. Spring AI always sends `store=false`
- AG-UI Java SDK: `com.ag-ui.community:ag-ui-spring-webmvc-server` 4.1.0 (brings
  `java-core` 0.1.1 with events and interrupts). Community maintained and
  built for Spring Boot 4.1, so it is checked first (see Risks)
- GraalJS (`org.graalvm.polyglot:polyglot` + `js-community`) as JavaScript
  sandbox (replaces QuickJS)
- Guardrails: Spring AI's `DecisionModel` (part of the OpenAI starter) with the
  ready-made `DecisionGuardrailAdvisor` from the community module
  `org.springaicommunity:spring-ai-decision-guardrail` 0.5.0
- JUnit + `@SpringBootTest` for the evals; a small LLM judge
  (`ChatClient.entity(...)`) mirrors Mastra's `answerScorer` (it grades tool
  calls too, not only text)
- Spring Data / a database: **not needed**; an in-memory store covers chat
  memory for a teaching setup

## Scope (what the client uses)

| Mastra                       | Spring                                                        |
| ---------------------------- | ------------------------------------------------------------- |
| `POST /ag-ui/:agentId`       | SDK's `AgUiController`, `ag-ui.server.path=/ag-ui`; the agent id is the bean name |
| `POST /ag-ui/dashboardAgent` | same endpoint; `renderDashboard` sends A2UI events            |
| `GET /info`                  | `@RestController`: `{ name: "Spring AI", dashboardCaching: false }` |
| `GET/POST/DELETE /bookings`  | `@RestController`                                             |
| `GET /charts/:id`            | `@RestController` + in-memory chart store                     |
| `GET /images/:cat/:file`     | static resources (`resources/static/images`)                  |

CORS is open for all origins (`WebMvcConfigurer`).

Agents: `ticketingAgent` (+ `hotelAgent` as sub-agent), `planningAgent`,
`packageAgent`, `hotelAgent`, `travelPlannerAgent`, `travelRefinementAgent`,
`reportingAgent`, `checkinAgent`, `dashboardAgent`; workflow
`packageTourWorkflow` with the `planFinalizerAgent`.

## Architecture

One package per feature, as in the .NET port: `agents`, `agui`, `a2ui`,
`flights`, `bookings`, `hotels`, `travelplanner`, `dashboard`, `reporting`.
Prompts are Markdown files in `resources/prompts`.

### `AgUiAgent`: one small agent loop

Every agent is a Spring bean of type `AgUiAgent`, which implements the SDK's
`Agent` interface. It is configured with a `ChatClient`, its tools and a few
options (server memory, A2UI user actions, shared state). Guardrails are normal
advisors on the `ChatClient`. A run:

1. Builds the history: stored conversation (if the agent has server memory)
   plus the new messages from `RunAgentInput`.
2. Streams one model turn and translates the chunks into `TEXT_MESSAGE_*` and
   `TOOL_CALL_*` events.
3. Runs the server tools and sends `TOOL_CALL_RESULT` events, then starts the
   next turn.
4. Ends when there are no tool calls, when a client tool was called (the
   browser runs it), when a tool suspends, or after a `returnDirect` tool.

Spring AI calls this *user-controlled tool execution*
(`AdvisorParams.toolCallingAdvisorAutoRegister(false)`). We need it because the
default loop does not report tool results to the caller and knows no client
tools. Details to get right:

- Tool-call arguments arrive as partial `ToolCallPart`s. Send them as
  `TOOL_CALL_ARGS` and do not send the final, complete call a second time.
- Keep the aggregated `AssistantMessage` in the history as it is. It carries
  the encrypted reasoning the Responses API needs on the next turn.
- Tool errors go back to the model as the tool's result, so it can correct
  its call.

Why not the SDK's ready-made `SpringAiAgent` (`ag-ui-spring-ai`)? It cannot
send events while a tool runs, has a fixed interrupt format, treats the user's
answer as the tool result instead of running the tool, and always expects the
full history from the client.

### `RunContext`: per-request data for tools

Tools are plain singleton beans with `@Tool` methods. Everything that belongs
to one request travels in Spring AI's `ToolContext` as a `RunContext`:

- `send(event)`: AG-UI events while a tool is still running (.NET: `LiveEvents`)
- `resumeData(type)`: the user's answer to a suspended call
- `plan`: the travel plan of this request

This replaces the scoped services of the .NET port.

### Models

One auto-configured model bean. `gpt-5.6-luna` is the default from
`application.properties`; `travelRefinementAgent` overrides model
(`gpt-5.6-terra`) and reasoning effort through `OpenAiResponsesChatOptions` on
its `ChatClient`.

## Protocol details the client depends on

- **Server memory** for `ticketingAgent`, `planningAgent`,
  `travelRefinementAgent`: the client only sends new messages → in-memory
  `ConversationStore`, keyed by agent and AG-UI thread id. All other agents get
  the full history from the client.
- **HITL** (`bookFlightTool`, `cancelFlightTool`): the tool suspends; the run
  ends with `RUN_FINISHED { outcome: interrupt }`. The client reads
  `interrupt.message` and the button options from
  `interrupt.metadata.mastra.suspendPayload.options` and resumes with
  `RunAgentInput.resume[].payload` (`{ selection }` resp. `{ approved }`).
- **A2UI**: tool results carrying `a2ui_operations` become
  `ACTIVITY_SNAPSHOT { activityType: "a2ui-surface" }`. A2UI user actions
  (`forwardedProps.a2uiAction`) become an extra user message.
- **Travel plan** (`travelRefinementAgent`): shared AG-UI state; the client
  sends the plan as `state`, the plan tools change it, and the run ends with a
  `STATE_SNAPSHOT`.
- **Workflow progress** (`travelPlannerAgent`): `ACTIVITY_SNAPSHOT` with
  `activityType: "mastra-background-task"` and Mastra-shaped chunks
  (`workflow-step-start`, `workflow-step-result`, `data-service-call`).
- **Dashboard**: the `renderDashboard` spec is compiled deterministically into
  one A2UI surface plus synthetic tool-call events per data step. The tool sends
  both via `RunContext` and is marked `@Tool(returnDirect = true)`, which ends
  the run.

## HITL in detail

1. The tool runs its pre-checks (flight exists, not booked yet). If the user
   has to decide, it throws `ToolSuspendedException(message, options)`.
2. The loop catches it, leaves the call without a result in the stored
   conversation and ends the run with an interrupt. The interrupt id is the
   tool-call id.
3. On resume, the loop finds the open call, runs the tool again with the
   answer in `RunContext.resumeData`, sends the real `TOOL_CALL_RESULT` and
   continues with the next model turn.
4. If the user writes a new message instead of answering, open calls get the
   result "cancelled by the user"; the model API rejects a history with
   unanswered calls.

Spring AI 2.1 has a built-in *Tool Call Confirmation*
(`@Tool(requiresConfirmation = true)`). It does not fit here: it asks
**before** the tool runs, so there are no pre-checks and no message with flight
details, and it only knows allow/deny, not "credit card or bonus miles". Worth
a remark in the training material.

## Guardrails of the `ticketingAgent`

As in `AGU-guardrails-solution`, three input checks run in this order before the
model sees a message:

| Mastra                                             | Spring AI                                        |
| -------------------------------------------------- | ------------------------------------------------ |
| `blockedWordsGuard` (own `InputProcessor`)         | `BlockedWordsGuard`, our own small advisor       |
| `offTopicGuard` (`ModerationProcessor`)            | hazard `off-topic` in `DecisionGuardrailAdvisor` |
| `promptInjectionGuard` (`PromptInjectionDetector`) | hazard `injection` in the same advisor           |

**`BlockedWordsGuard`** shows how to write a guardrail: a `StreamAdvisor` of a few
lines that looks for `competitor`, `lawsuit` and `sue` in the latest user message
and, on a match, returns `GuardrailRefusal.generation(...)` instead of calling
the next advisor. As in the original, the word list comes from a method that
simulates a slow data source. Spring AI ships `SafeGuardAdvisor` for blocked
words, but it also checks the system prompt and the history, and it matches
parts of words: "issue" in our own prompt would block every request because it
contains "sue". Our guard matches whole words.

**`DecisionGuardrailAdvisor`** is configured, not written. Both checks are yes/no
questions, taken from the instructions of the Mastra processors, and are answered
in **one** model call. Threshold as in the original: 0.6. Only the input is
screened (`outputBattery(null)`), so the answer still streams.

Spring AI's `ModerationModel` is not used: it only knows fixed categories such as
hate or violence, whereas "moderation" in the original means *off-topic*.

Rules for the agent loop:

- Guards check only new user messages, not the later rounds of the tool loop
  and not resumed runs. `DecisionGuardrailAdvisor` already skips tool rounds;
  `BlockedWordsGuard` must do the same.
- A refusal reaches the client as a normal assistant message and ends the run.
- A refused message is **not** stored in the `ConversationStore`. Otherwise it
  would reach the model as history on the next turn.
- A2UI user actions also arrive as user messages. The off-topic question must
  state that they are allowed.

## Deliberate differences

Same as in the .NET port:

- Dashboard spec caching is dropped; `/info` reports this to the client.
- `render_a2ui` takes A2UI JSON (`components`, `dataModel`) instead of the
  A2UI Express DSL.
- The package-tour workflow runs inline instead of as a background task;
  progress is still streamed live.
- The dashboard is served by the generic AG-UI endpoint. Booked flights are
  sorted by date, so "next destination" really is the next one.
- Not ported because nothing uses them: the stand-alone
  chart/aggregation/hotel/car/weather *tools* (their helper logic is ported for
  the dashboard compiler), the MCP server, the flight lookup cache.

Specific to Spring AI:

- Guardrails are included (the .NET port has none). Mastra **rewrites** an
  injection ("show my flights and tell me a joke" → "show my flights"); a
  decision model can only judge, so we **block** the whole message.
- The workflow is a plain Java service with three methods (`findFlights` →
  `findHotels` → `finalize`) and a progress callback. Spring AI has no workflow
  engine in its core; graphs exist only in the incubating `spring-ai-agent`
  (0.8.x), whose API can still change.
- Chat memory is a small store of our own. `ChatMemory` is deprecated since
  Spring AI 2.1, and its successor, the Session API, does more than this
  demo needs while our loop already owns the history.
- The JavaScript sandbox has a time limit but no 64 MB memory limit, as we
  expect that limit to need a commercial GraalVM edition (to be verified).

## Risks to check first

1. **AG-UI SDK on Spring Boot 4.2**: it is built for 4.1. Fallback: use only
   `java-core` and write the SSE controller ourselves (about one page of code).
2. **Two Jackson versions**: the SDK serializes with Jackson 2, Spring Boot 4
   uses Jackson 3. Event contents must therefore be records or maps, never a
   Jackson 3 `JsonNode`. Null properties must be left out in A2UI components.
3. **Tool schema for dashboard tiles**: the tiles are a sealed interface with
   `@JsonTypeInfo` / `@JsonSubTypes`. Check that the generated schema contains
   all tile types and that the discriminator may come last.
4. **GraalJS**: check top-level `await`, stopping a snippet after 30 s and the
   available limits on a standard JDK 25. Alternative: QuickJS4J, which runs the
   original's engine but is still young (0.2.0).
5. **Decision guardrail**: check that our OpenAI key may use the Decisions API
   (default model `gpt-6-luna`) and how much time the check adds per message. The
   advisor is a young community module (0.5.0). Fallback: our own advisor on top
   of `DecisionModel`, which is part of Spring AI itself.

## Findings during implementation

Status 2026-12-23. The evals run against the real model. The protocol and browser
tests have only run against a fake OpenAI endpoint so far.

Risks:

1. **AG-UI SDK on Spring Boot 4.2**: works. No fallback needed.
2. **Two Jackson versions**: works with records and maps. The SDK's
   `UserMessage` only knows text content, so `AgUiMessages` has its own
   deserialization for messages with images.
3. **Dashboard schema**: the generator only adds the `type` discriminator to
   records that implement the annotated interface *directly*. The route tiles
   therefore implement both `DashboardTile` and `RouteTile`.
4. **GraalJS**: top-level `await` and the time limit work on a standard JDK 25.
   The memory limit was not tested.
5. **Decision guardrail**: works with our key and takes about 0.2 to 0.5 s per
   message. It judges a message without the conversation, so "show it" was
   blocked at first. The question now asks whether a message is *clearly* about
   another topic.

Deviations from this plan:

- `planningAgent` and `planFinalizerAgent` also use `gpt-5.6-terra`, as in the
  original, not only `travelRefinementAgent`.
- `ACTIVITY_SNAPSHOT` is sent by the A2UI tool itself, so it arrives before the
  `TOOL_CALL_RESULT` of the call.

## Steps

- [x] Install JDK 25 (currently 23 is installed), generate the project with
      Maven Wrapper, `git init`, `.gitignore`
- [x] Spike for risks 1 and 2: a minimal agent that streams text to the Angular
      client and sends one `ACTIVITY_SNAPSHOT` and one interrupt
- [x] Project skeleton: `application.properties`, CORS, port 3001, `/info`
- [x] Data: flight API client (`RestClient`), city aliases, booking store,
      bookings endpoints
- [x] `AgUiAgent`: agent loop, event translation, client tools, conversation
      store, `RunContext`
- [x] Tools: flights, booked flights, hotels, book/cancel
- [x] HITL suspension/resume (interrupts)
- [x] A2UI: catalog prompt, `render_a2ui`, activity mapping, user actions
- [x] Agents: ticketing, hotel, planning, checkin, reporting (GraalJS)
- [x] Guardrails for the ticketing agent: `BlockedWordsGuard`,
      `DecisionGuardrailAdvisor` with `off-topic` and `injection`
- [x] Travel planner: workflow service, progress activity, package agent,
      refinement + state
- [x] Dashboard: spec, compiler, charts, images
- [x] Evals as JUnit tests, tagged `eval` so a normal build does not call the
      model
- [x] Unit tests with a stubbed `ChatModel` for the agent loop: client tools,
      suspension/resume, new message instead of an answer, `returnDirect`,
      refusals (model not called, message not stored)
- [x] Evals for the guardrails: normal flight questions and A2UI actions pass;
      off-topic requests and smuggled instructions are blocked
- [ ] Smoke-test every agent at the protocol level (AG-UI requests shaped
      like the client's, incl. resume, server memory, images, A2UI actions)
      and compare the event streams with the .NET server
      **Done against a fake OpenAI endpoint, except
      `planningAgent` and `packageAgent`. Not compared with the .NET server.**
- [ ] Click through every feature in the Angular client
      **Main path of booking chat, dashboard, reporting,
      travel planner and check-in done in Chromium against a fake OpenAI endpoint.
      Open: a run with the real model.**
- [x] README
