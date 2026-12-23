package com.flights42.aiserver;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.decision.DecisionModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.RestClient;

import com.flights42.aiserver.flights.Flight;
import com.flights42.aiserver.flights.FlightApi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/** Talks to the server via HTTP with requests shaped like the ones of the Angular client. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "spring.ai.openai.api-key=test")
class ServerTests {

    @TestConfiguration
    static class Config {

        @Bean
        @Primary
        StubChatModel stubChatModel() {
            return new StubChatModel();
        }
    }

    private static final Flight FLIGHT = new Flight(516, "Graz", "Paris", "2027-01-02T15:40:00.000Z", 5);

    @Autowired
    StubChatModel model;

    @MockitoBean
    FlightApi flightApi;

    @MockitoBean
    DecisionModel decisionModel;

    @LocalServerPort
    int port;

    @BeforeEach
    void setUp() {
        model.reset();
        when(flightApi.findById(anyInt())).thenReturn(java.util.Optional.of(FLIGHT));
        when(flightApi.findByIds(any())).thenReturn(List.of(FLIGHT));
        when(flightApi.search(anyString(), anyString(), any())).thenReturn(List.of(FLIGHT));
    }

    @Test
    void servesInfoBookingsAndImages() {
        assertThat(get("/info")).isEqualTo("{\"name\":\"Spring AI\",\"dashboardCaching\":false}");
        assertThat(get("/bookings")).contains("\"flights\":[{\"id\":516").doesNotContain("\"day\"");
        assertThat(http().get().uri("/images/cars/bmw-5.webp").retrieve().toEntity(byte[].class).getHeaders().getContentType())
                .hasToString("image/webp");
    }

    @Test
    void allowsCrossOriginRequests() {
        var headers = http().options().uri("/bookings/3")
                .header("Origin", "http://localhost:4200").header("Access-Control-Request-Method", "DELETE")
                .retrieve().toBodilessEntity().getHeaders();
        assertThat(headers.getAccessControlAllowOrigin()).isEqualTo("*");
    }

    @Test
    void reportsUnknownAgents() {
        var status = http().post().uri("/ag-ui/nobody").contentType(MediaType.APPLICATION_JSON).body(request("", ""))
                .exchange((_, response) -> response.getStatusCode().value());
        assertThat(status).isEqualTo(404);
    }

    @Test
    void understandsImages() {
        model.answerText("A ticket");

        post("checkinAgent", """
                {"id":"1","role":"user","content":[
                  {"type":"text","text":"Here is my ticket"},
                  {"type":"image","source":{"type":"data","value":"AAAA","mimeType":"image/jpeg"}}]}""", "");

        var message = (UserMessage) model.lastPrompt().getInstructions().getLast();
        assertThat(message.getText()).isEqualTo("Here is my ticket");
        assertThat(message.getMedia().getFirst().getData()).hasToString("data:image/jpeg;base64,AAAA");
    }

    @Test
    void sendsToolResults() {
        model.callTool("c1", "findBookedFlightsTool", "{}").answerText("One flight");

        var events = post("planningAgent", "{\"id\":\"1\",\"role\":\"user\",\"content\":\"My flights?\"}", "");

        assertThat(events).contains("\"type\":\"TOOL_CALL_RESULT\"", "\"toolCallId\":\"c1\"", "One flight");
    }

    @Test
    void compilesTheDashboard() {
        model.callTool("c1", "renderDashboard", """
                {"tiles":[{"from":"Graz","to":"Paris","type":"flightsTable"},{"type":"delayShareChart","from":"Graz","to":"Paris"},
                {"type":"delaysPerDayChart","from":"Graz","to":"Paris"},{"type":"delayedFlightsTable","from":"Graz","to":"Paris","maxRows":3},
                {"type":"boardingPasses"},{"type":"bookedFlightsList"},{"type":"flightSearch"},{"type":"rentalCars"},{"type":"hotels"},{"type":"weatherList"}]}""");

        var events = post("dashboardAgent", "{\"id\":\"1\",\"role\":\"user\",\"content\":\"Dashboard\"}", "");

        assertThat(events)
                .contains("\"activityType\":\"a2ui-surface\"", "\"a2ui_operations\":[{\"version\":\"1.0\",\"createSurface\":")
                .contains("\"toolCallName\":\"renderFlightChart\"", "\\\"ok\\\":true")
                .doesNotContain("RUN_ERROR", ":null");
        assertThat(model.prompts).hasSize(1);

        var chart = events.replaceAll("(?s).*?(/charts/[^\"\\\\]+\\.svg).*", "$1");
        assertThat(get(chart)).startsWith("<?xml").contains("On-time vs. delayed (Graz → Paris)");
    }

    @Test
    void reportsTheProgressOfTheWorkflow() {
        model.callTool("c1", "packageTourWorkflow", """
                {"userPrompt":"Paris","hotels":[{"city":"Paris"}],"flights":[
                {"from":"Graz","to":"Paris","date":"2027-01-02"},{"from":"Paris","to":"Graz","date":"2027-01-04"}]}""")
                .answerText("{\"summary\":\"Trip\",\"flights\":[],\"hotels\":[]}")
                .answerText("Here is your trip");

        var events = post("travelPlannerAgent", "{\"id\":\"1\",\"role\":\"user\",\"content\":\"Paris\"}", "");

        assertThat(events).contains("mastra-background-task", "\"status\":\"started\"", "\"status\":\"completed\"",
                "workflow-step-start", "workflow-step-result", "data-service-call", "Budget Hotel Paris",
                "Here is your trip").doesNotContain("RUN_ERROR");
    }

    @Test
    void rendersA2uiForAUserAction() {
        model.answerText("Searching");

        post("dashboardAgent", "", "\"a2uiAction\":{\"userAction\":{\"name\":\"dashboardFlightSearch\"}}");

        assertThat(model.lastPrompt().getInstructions().getLast().getText())
                .isEqualTo("A2UI user action:\n{\"name\":\"dashboardFlightSearch\"}");
    }

    private String post(String agentId, String message, String forwardedProps) {
        return http().post().uri("/ag-ui/" + agentId).contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.TEXT_EVENT_STREAM).body(request(message, forwardedProps)).retrieve().body(String.class);
    }

    private static String request(String message, String forwardedProps) {
        return """
                {"threadId":"t","runId":"r","state":{},"messages":[%s],"tools":[{"name":"messageWidget","description":"Shows text",
                "parameters":{"type":"object","properties":{"text":{"type":"string"}},"required":["text"],"additionalProperties":false}}],
                "context":[],"forwardedProps":{%s}}""".formatted(message, forwardedProps);
    }

    private String get(String path) {
        return http().get().uri(path).retrieve().body(String.class);
    }

    private RestClient http() {
        return RestClient.create("http://localhost:" + port);
    }
}
