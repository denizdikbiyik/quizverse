package com.quizverse.catalog.domain;

/** The 13 supported question types. Every type may additionally carry media (image/audio/video) or a code snippet. */
public enum QuestionType {
    SINGLE_CHOICE,
    MULTIPLE_CHOICE,
    TRUE_FALSE,
    SHORT_TEXT,
    ESSAY,
    FILL_BLANKS,
    NUMERIC,
    SLIDER,
    MATCHING,
    ORDERING,
    CATEGORIZE,
    IMAGE_CHOICE,
    HOTSPOT
}
