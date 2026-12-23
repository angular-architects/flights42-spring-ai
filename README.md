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
