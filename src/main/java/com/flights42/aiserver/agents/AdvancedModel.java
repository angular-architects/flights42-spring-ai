package com.flights42.aiserver.agents;

import org.springframework.ai.openai.responses.OpenAiResponsesChatOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** The stronger (and slower) model for planning tasks. The default one is set in application.properties. */
@Component
class AdvancedModel {

    private final String name;

    AdvancedModel(@Value("${flights42.advanced-model}") String name) {
        this.name = name;
    }

    OpenAiResponsesChatOptions.Builder options() {
        return OpenAiResponsesChatOptions.builder().model(name);
    }
}
