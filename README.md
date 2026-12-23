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

## Differences to the Mastra version

- For simplicity, the dashboard does not cache specs.
- The guardrail against prompt injection blocks the whole message instead of
  rewriting it.
