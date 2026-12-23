package com.flights42.aiserver.agents;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.stream.Collectors;

import org.springframework.core.io.ClassPathResource;

/** The system prompts are Markdown files in resources/prompts. */
final class Prompts {

    private Prompts() {
    }

    static String load(String... names) {
        return Arrays.stream(names).map(Prompts::read).collect(Collectors.joining("\n\n"));
    }

    private static String read(String name) {
        try {
            return new ClassPathResource("prompts/" + name + ".md").getContentAsString(StandardCharsets.UTF_8);
        }
        catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
