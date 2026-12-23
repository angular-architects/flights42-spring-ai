package com.flights42.aiserver.dashboard;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.ai.support.ToolCallbacks;

import static org.assertj.core.api.Assertions.assertThat;

class DashboardTileTests {

    @Test
    void describesAllTilesToTheModel() {
        var schema = ToolCallbacks.from(new DashboardTools(null))[0].getToolDefinition().inputSchema();

        var tiles = JsonMapper.shared().readTree(schema).at("/properties/tiles/items/anyOf");
        assertThat(tiles).hasSize(10).allSatisfy(tile -> {
            assertThat(tile.at("/properties/type/const").isString()).isTrue();
            assertThat(tile.path("required").toString()).contains("type");
        });
    }
}
