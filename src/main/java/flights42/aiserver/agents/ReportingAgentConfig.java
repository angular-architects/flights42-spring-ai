package flights42.aiserver.agents;

import flights42.aiserver.agui.AgUiAgent;
import flights42.aiserver.reporting.JavaScriptTools;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class ReportingAgentConfig {

    @Bean
    AgUiAgent reportingAgent(ChatClient.Builder builder, JavaScriptTools javaScript) {
        return new AgUiAgent(builder.defaultSystem(Prompts.load("reporting-agent")).build()).tools(javaScript);
    }
}
