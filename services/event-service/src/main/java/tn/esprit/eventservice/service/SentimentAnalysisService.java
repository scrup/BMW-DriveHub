package tn.esprit.eventservice.service;

import org.springframework.stereotype.Service;
import tn.esprit.eventservice.enums.SentimentType;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Local bilingual (FR/EN) lexicon-based sentiment analyzer with basic negation handling.
 * <p>
 * This is a deterministic rule/lexicon engine ({@code LEXICON_V1}), not a trained ML model.
 * It never infers sentiment from numeric ratings and never auto-hides negative comments.
 */
@Service
public class SentimentAnalysisService implements ISentimentAnalyzer {

    public static final String METHOD_NAME = "LEXICON_V1";

    private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{InCombiningDiacriticalMarks}+");
    private static final Pattern NON_LETTER_SPACE = Pattern.compile("[^a-z\\s]");

    private static final Set<String> NEGATION_WORDS = Set.of(
            "not", "no", "never", "neither", "nor", "without", "hardly", "barely",
            "pas", "jamais", "aucun", "aucune", "sans", "rien", "ni", "guere", "point"
    );

    private static final Set<String> POSITIVE_WORDS = Stream.of(
            // English
            "amazing", "awesome", "best", "brilliant", "clean", "comfortable", "enjoyable",
            "enjoyed", "excellent", "exceptional", "fantastic", "friendly", "fun", "good",
            "great", "helpful", "impressive", "incredible", "love", "loved", "memorable",
            "nice", "organized", "outstanding", "perfect", "pleasant", "professional",
            "recommend", "recommended", "smooth", "superb", "top", "welcoming", "wonderful",
            // French (accent-stripped)
            "accueil", "accueillant", "accueillante", "agreable", "aimable", "adore",
            "bien", "bon", "bonne", "bravo", "chaleureux", "competents", "competent",
            "convivial", "efficace", "excellente", "exceptionnel",
            "fantastique", "felicitations", "fluide", "formidable", "genial", "geniale",
            "impeccable", "impressionnant", "incroyable", "magnifique", "meilleur",
            "merveilleux", "organise", "organisee", "parfait", "parfaite",
            "plaisir", "positif", "positive", "professionnel", "professionnelle",
            "recommande", "remarquable", "reussi", "reussie", "satisfait", "satisfaite",
            "super", "superbe", "sympa", "sympathique"
    ).collect(Collectors.toUnmodifiableSet());

    private static final Set<String> NEGATIVE_WORDS = Stream.of(
            // English
            "awful", "bad", "boring", "broken", "chaotic", "crowded", "delayed",
            "disappointed", "disappointing", "disorganized", "fail", "failed", "horrible",
            "incompetent", "late", "mess", "messy", "poor", "problem", "problems",
            "rude", "slow", "terrible", "unhelpful", "unorganized", "unpleasant",
            "unprofessional", "waste", "worst",
            // French (accent-stripped)
            "annule", "attente", "catastrophe", "catastrophique", "chaotique", "cher",
            "decevant", "decevante", "deception", "decu", "decue", "desorganise",
            "desorganisee", "desagreable", "difficile", "dommage", "ennuyeux", "ennuyeuse",
            "erreur", "impoli", "inacceptable", "incompetente",
            "inutile", "lent", "lente", "mal", "mauvais", "mauvaise", "mediocre",
            "neglige", "nul", "nulle", "penible", "pire", "probleme", "problemes",
            "retard", "retards", "sale"
    ).collect(Collectors.toUnmodifiableSet());

    @Override
    public SentimentResult analyze(String comment) {
        if (comment == null || comment.isBlank()) {
            return new SentimentResult(SentimentType.UNKNOWN, null, METHOD_NAME);
        }

        List<String> tokens = tokenize(comment);
        if (tokens.isEmpty()) {
            return new SentimentResult(SentimentType.UNKNOWN, null, METHOD_NAME);
        }

        int matched = 0;
        double sum = 0.0;

        for (int i = 0; i < tokens.size(); i++) {
            String token = tokens.get(i);
            int polarity = 0;
            if (POSITIVE_WORDS.contains(token)) {
                polarity = 1;
            } else if (NEGATIVE_WORDS.contains(token)) {
                polarity = -1;
            }

            if (polarity != 0) {
                boolean negated = isNegated(tokens, i);
                sum += negated ? -polarity : polarity;
                matched++;
            }
        }

        if (matched == 0) {
            return new SentimentResult(SentimentType.UNKNOWN, null, METHOD_NAME);
        }

        double rawScore = sum / matched;
        double clampedScore = Math.max(-1.0, Math.min(1.0, rawScore));
        double roundedScore = Math.round(clampedScore * 10000.0) / 10000.0;

        SentimentType sentiment;
        if (roundedScore > 0.15) {
            sentiment = SentimentType.POSITIVE;
        } else if (roundedScore < -0.15) {
            sentiment = SentimentType.NEGATIVE;
        } else {
            sentiment = SentimentType.NEUTRAL;
        }

        return new SentimentResult(sentiment, roundedScore, METHOD_NAME);
    }

    private boolean isNegated(List<String> tokens, int index) {
        int start = Math.max(0, index - 2);
        for (int j = start; j < index; j++) {
            if (NEGATION_WORDS.contains(tokens.get(j))) {
                return true;
            }
        }
        return false;
    }

    private List<String> tokenize(String text) {
        // Replace common French apostrophe contractions ("n'est", "d'accord", "l'accueil") with spaces
        String pre = text.replace('\'', ' ').replace('’', ' ');
        String decomposed = Normalizer.normalize(pre, Normalizer.Form.NFD);
        String stripped = COMBINING_MARKS.matcher(decomposed).replaceAll("");
        String cleaned = NON_LETTER_SPACE.matcher(stripped.toLowerCase(Locale.ROOT)).replaceAll(" ").trim();
        if (cleaned.isEmpty()) {
            return List.of();
        }
        return List.of(cleaned.split("\\s+"));
    }
}
