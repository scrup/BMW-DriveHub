package tn.esprit.eventservice.service;

import org.junit.jupiter.api.Test;
import tn.esprit.eventservice.enums.SentimentType;

import static org.assertj.core.api.Assertions.assertThat;

class SentimentAnalysisServiceTest {

    private final SentimentAnalysisService analyzer = new SentimentAnalysisService();

    @Test
    void detectsPositiveNegativeNeutralAndUnknownComments() {
        ISentimentAnalyzer.SentimentResult positive = analyzer.analyze(
                "Organisation excellente et accueil chaleureux, expérience formidable !"
        );
        assertThat(positive.sentiment()).isEqualTo(SentimentType.POSITIVE);
        assertThat(positive.score()).isGreaterThan(0.15);
        assertThat(positive.method()).isEqualTo(SentimentAnalysisService.METHOD_NAME);

        ISentimentAnalyzer.SentimentResult negative = analyzer.analyze(
                "Terrible organization, long wait and disappointing venue."
        );
        assertThat(negative.sentiment()).isEqualTo(SentimentType.NEGATIVE);
        assertThat(negative.score()).isLessThan(-0.15);

        ISentimentAnalyzer.SentimentResult neutral = analyzer.analyze(
                "Great cars but terrible parking."
        );
        assertThat(neutral.sentiment()).isEqualTo(SentimentType.NEUTRAL);
        assertThat(neutral.score()).isBetween(-0.15, 0.15);

        ISentimentAnalyzer.SentimentResult unknownEmpty = analyzer.analyze("   ");
        assertThat(unknownEmpty.sentiment()).isEqualTo(SentimentType.UNKNOWN);
        assertThat(unknownEmpty.score()).isNull();

        ISentimentAnalyzer.SentimentResult unknownNoClues = analyzer.analyze("BMW M4 2027 Tunis");
        assertThat(unknownNoClues.sentiment()).isEqualTo(SentimentType.UNKNOWN);
        assertThat(unknownNoClues.score()).isNull();
    }

    @Test
    void handlesSimpleNegationsInFrenchAndEnglish() {
        ISentimentAnalyzer.SentimentResult negatedPositiveFr = analyzer.analyze("L'organisation n'est pas bien.");
        assertThat(negatedPositiveFr.sentiment()).isEqualTo(SentimentType.NEGATIVE);
        assertThat(negatedPositiveFr.score()).isLessThan(0.0);

        ISentimentAnalyzer.SentimentResult negatedPositiveEn = analyzer.analyze("Not good and not helpful.");
        assertThat(negatedPositiveEn.sentiment()).isEqualTo(SentimentType.NEGATIVE);
        assertThat(negatedPositiveEn.score()).isLessThan(0.0);

        ISentimentAnalyzer.SentimentResult negatedNegativeEn = analyzer.analyze("No problems and not bad.");
        assertThat(negatedNegativeEn.sentiment()).isEqualTo(SentimentType.POSITIVE);
        assertThat(negatedNegativeEn.score()).isGreaterThan(0.0);
    }
}
