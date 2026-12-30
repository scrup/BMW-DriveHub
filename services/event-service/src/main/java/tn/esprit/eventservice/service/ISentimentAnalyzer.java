package tn.esprit.eventservice.service;

import tn.esprit.eventservice.enums.SentimentType;

/**
 * Extensible contract for comment sentiment analysis.
 * Implementations can be swapped without modifying FeedbackServiceImpl.
 */
public interface ISentimentAnalyzer {

    SentimentResult analyze(String comment);

    record SentimentResult(
            SentimentType sentiment,
            Double score,
            String method
    ) {
    }
}
