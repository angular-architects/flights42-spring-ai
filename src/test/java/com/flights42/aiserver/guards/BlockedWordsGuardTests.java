package com.flights42.aiserver.guards;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class BlockedWordsGuardTests {

    @ParameterizedTest
    @CsvSource({ "I will SUE you, true", "I have an issue with my flight, false" })
    void matchesWholeWords(String text, boolean blocked) {
        assertThat(BlockedWordsGuard.containsBlockedWord(text)).isEqualTo(blocked);
    }
}
