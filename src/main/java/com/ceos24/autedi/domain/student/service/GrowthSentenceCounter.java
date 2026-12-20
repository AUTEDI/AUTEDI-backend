package com.ceos24.autedi.domain.student.service;

import java.text.BreakIterator;
import java.util.Locale;

final class GrowthSentenceCounter {
    private GrowthSentenceCounter() {}

    static int count(String text) {
        var sentences = BreakIterator.getSentenceInstance(Locale.ENGLISH);
        sentences.setText(text);
        int count = 0;
        int start = sentences.first();
        for (int end = sentences.next(); end != BreakIterator.DONE; end = sentences.next()) {
            if (text.substring(start, end).codePoints().anyMatch(Character::isLetterOrDigit)) count++;
            start = end;
        }
        return count;
    }
}
