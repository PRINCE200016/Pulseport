package com.pulseport.buddy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Proposal checks use the limits of the log endpoints and the D18 edit window. */
class BuddyReplyParserTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 10, 9);
    private static final Map<Long, String> TYPES = Map.of(3L, "Cardio", 7L, "Yoga");

    private static BuddyReplyParser.Parsed parse(String json) {
        return BuddyReplyParser.parse(json, TODAY, TYPES);
    }

    @Test
    void plainText() {
        BuddyReplyParser.Parsed p = parse("{\"type\":\"TEXT\",\"reply\":\" Waah! Keep going \",\"proposal\":null}");
        assertThat(p.type()).isEqualTo("TEXT");
        assertThat(p.reply()).isEqualTo("Waah! Keep going");
        assertThat(p.proposal()).isNull();
        assertThat(p.proposalRejected()).isFalse();
    }

    @Test
    void validProposalTakesTheWorkoutNameFromTheServer() {
        BuddyReplyParser.Parsed p = parse("""
                ```json
                {"type":"LOG_PROPOSAL","reply":"Save kar doon?","proposal":{"date":"2026-10-08","steps":null,
                 "sleepMinutes":420,"waterGlasses":8,"workouts":[{"workoutTypeId":3,"name":"Anything","minutes":45}]}}
                ```""");
        assertThat(p.type()).isEqualTo("LOG_PROPOSAL");
        assertThat(p.proposal().date()).isEqualTo(TODAY.minusDays(1));
        assertThat(p.proposal().steps()).isNull();
        assertThat(p.proposal().sleepMinutes()).isEqualTo(420);
        assertThat(p.proposal().waterGlasses()).isEqualTo(8);
        assertThat(p.proposal().workouts()).singleElement().satisfies(w -> {
            assertThat(w.workoutTypeId()).isEqualTo(3L);
            assertThat(w.name()).isEqualTo("Cardio");
            assertThat(w.minutes()).isEqualTo(45);
        });
    }

    @Test
    void missingDateMeansToday() {
        assertThat(parse("{\"type\":\"LOG_PROPOSAL\",\"reply\":\"ok\",\"proposal\":{\"steps\":6000}}").proposal().date())
                .isEqualTo(TODAY);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"steps\":100001}", "{\"steps\":-1}", "{\"steps\":12.5}", "{\"steps\":\"6000\"}",
            "{\"sleepMinutes\":1441}", "{\"waterGlasses\":31}",
            "{\"date\":\"2026-10-10\",\"steps\":10}", "{\"date\":\"2026-10-02\",\"steps\":10}", "{\"date\":\"yesterday\",\"steps\":10}",
            "{\"workouts\":[{\"workoutTypeId\":99,\"minutes\":30}]}", "{\"workouts\":[{\"workoutTypeId\":3,\"minutes\":0}]}",
            "{\"workouts\":[{\"workoutTypeId\":3,\"minutes\":601}]}", "{\"workouts\":[{\"workoutTypeId\":3}]}",
            "{\"workouts\":{\"workoutTypeId\":3,\"minutes\":30}}",
            "{\"steps\":null,\"sleepMinutes\":null,\"waterGlasses\":null,\"workouts\":[]}"
    })
    void invalidProposalsBecomeText(String proposal) {
        BuddyReplyParser.Parsed p = parse("{\"type\":\"LOG_PROPOSAL\",\"reply\":\"Save kar doon?\",\"proposal\":" + proposal + "}");
        assertThat(p.type()).isEqualTo("TEXT");
        assertThat(p.proposal()).isNull();
        assertThat(p.proposalRejected()).isTrue();
    }

    @Test
    void tooManyWorkoutsAreRejected() {
        String w = "{\"workoutTypeId\":3,\"minutes\":10}";
        String list = String.join(",", java.util.Collections.nCopies(BuddyReplyParser.MAX_WORKOUTS + 1, w));
        assertThat(parse("{\"type\":\"LOG_PROPOSAL\",\"reply\":\"ok\",\"proposal\":{\"workouts\":[" + list + "]}}").proposalRejected()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "not json", "[1,2]", "{\"type\":\"TEXT\"}", "{\"type\":\"TEXT\",\"reply\":\"  \"}", "{\"reply\":42}"})
    void unusableRepliesReturnNull(String text) {
        assertThat(parse(text)).isNull();
    }

    @Test
    void longRepliesAreCut() {
        String reply = "a".repeat(BuddyReplyParser.MAX_REPLY_CHARS + 50);
        assertThat(parse("{\"type\":\"TEXT\",\"reply\":\"" + reply + "\"}").reply()).hasSize(BuddyReplyParser.MAX_REPLY_CHARS);
    }
}
