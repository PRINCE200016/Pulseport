package com.pulseport.support;

import com.pulseport.buddy.ai.AiClient;
import org.springframework.context.annotation.Primary;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Replaces Gemini in every integration test (D35: CI never calls the provider). Answers are queued
 * by the test; with nothing queued it answers a short TEXT reply. Every request is captured so tests
 * can check what would have been sent.
 */
@Primary
public class FakeAiClient implements AiClient {

    private final Deque<Object> answers = new ArrayDeque<>();
    private final List<AiRequest> requests = new ArrayList<>();

    public synchronized void reset() {
        answers.clear();
        requests.clear();
    }

    public synchronized void answer(String text) {
        answers.add(text);
    }

    /** The next call fails as the provider would (timeout, 429, 5xx). */
    public synchronized void fail(String reason) {
        answers.add(new AiUnavailableException(reason));
    }

    public synchronized List<AiRequest> requests() {
        return List.copyOf(requests);
    }

    @Override
    public synchronized AiReply generate(AiRequest request) {
        requests.add(request);
        Object next = answers.poll();
        if (next instanceof AiUnavailableException e) {
            throw e;
        }
        return new AiReply(next != null ? (String) next : "{\"type\":\"TEXT\",\"reply\":\"Keep going, champ!\",\"proposal\":null}", 42);
    }
}
