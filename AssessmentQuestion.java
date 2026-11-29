package com.pathfinder.model;

import java.util.List;

public record AssessmentQuestion(
        long id,
        String text,
        String type,
        String difficulty,
        String explanation,
        Integer ratingMin,
        Integer ratingMax,
        List<Option> options) {
    public record Option(long id, String text, boolean correct, double score) { }
}
