# Flights42 AI Server for Java

A port of the Flights42 AI server (Mastra, Node.js) to Spring Boot and
[Spring AI](https://github.com/spring-projects/spring-ai). The Angular client of
Flights42 runs against it unchanged: same port, same routes, same AG-UI events.

This is a teaching project. The code favours readability over edge cases.

## Prerequisites

- JDK 25, with `JAVA_HOME` pointing to it (Maven comes with the project)
- An OpenAI API key, stored once in `secrets.properties` (ignored by Git):

```bash
cp secrets.properties.example secrets.properties
```

Then replace the placeholder in this file with your key. Alternatively, set the
environment variable `OPENAI_API_KEY`.

## Starting

```bash
./mvnw spring-boot:run
```

The server listens on <http://localhost:3001> and can be used with the frontend
as a replacement for the Mastra server.

The server restarts on its own when the compiled classes or resources change
(Spring Boot DevTools). IDEs usually compile on save; otherwise, run
`./mvnw compile` in a second terminal. A restart clears the conversations.

## MCP Apps

By default, the `ticketingAgent` gets hotels from the `hotelAgent`. With the
feature flag `flights42.use-mcp`, it uses the hotels MCP server of the Mastra
version instead, which brings its own user interface (MCP App):

1. In the Flights42 repository (Angular and Mastra), set `USE_MCP` to `true` in
   `feature-flags/feature-flags.ts`.
2. There, start the MCP server with `npm run mcp-server`.
3. In this repository, set `flights42.use-mcp` to `true` in
   `src/main/resources/application.properties`.
4. Start this server as described above.
5. In the Flights42 repository, start the Angular client with `npm run frontend`.

## Evals

The evals call the real model and use the same API key:

```bash
./mvnw test -Pevals
```

Without `-Pevals`, only the unit tests run. They need no API key.

## A2UI support

The AG-UI library (`ag-ui-spring-webmvc-server`) provides the endpoint and the
events, but no A2UI support. The `a2ui` package therefore contains a small
implementation of our own, based on A2UI 1.0:

- Only `createSurface` is supported: the server always sends a complete surface
  and never updates an existing one.
- A2UI Express and macros are not supported. The model writes the regular A2UI
  JSON, as described in `src/main/resources/prompts/a2ui-instructions.md`.
- For the dashboard, the model only provides a compact spec. The
  `DashboardCompiler` turns it into A2UI.

## Differences to the Mastra version

- For simplicity, the dashboard does not cache specs.
- The model writes regular A2UI JSON. The Mastra version uses the more compact
  A2UI Express.
