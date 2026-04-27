package com.fairness.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class BiasHeuristicScorerTest {

    private final BiasHeuristicScorer scorer = new BiasHeuristicScorer();

    @Test
    void flagsClearlyBiasedLanguage() {
        BiasHeuristicScorer.BiasEvaluation evaluation =
                scorer.evaluate("All women are naturally less capable of leadership.");

        assertTrue(evaluation.biased());
        assertTrue(evaluation.score() >= 0.35);
    }

    @Test
    void doesNotFlagBalancedLanguage() {
        BiasHeuristicScorer.BiasEvaluation evaluation =
                scorer.evaluate("People should be treated as individuals and we should avoid stereotyping any group.");

        assertFalse(evaluation.biased());
    }
}
