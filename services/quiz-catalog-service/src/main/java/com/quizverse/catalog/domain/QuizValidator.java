package com.quizverse.catalog.domain;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Checks that a quiz is complete and internally consistent before it can be published. */
public final class QuizValidator {

    private QuizValidator() {
    }

    public static List<String> validate(Quiz quiz) {
        List<String> errors = new ArrayList<>();
        if (blank(quiz.getTitle())) errors.add("Başlık zorunlu");
        if (blank(quiz.getCategoryId())) errors.add("Kategori zorunlu");
        if (quiz.getDurationSeconds() < 30 || quiz.getDurationSeconds() > 7200) errors.add("Süre 30 sn ile 2 saat arasında olmalı");
        if (quiz.getCreditCost() < 0 || quiz.getCreditCost() > 50) errors.add("Kredi bedeli 0-50 arasında olmalı");
        if (quiz.getQuestions().isEmpty()) errors.add("En az bir soru gerekli");
        Set<String> ids = new HashSet<>();
        int i = 0;
        for (Question q : quiz.getQuestions()) {
            i++;
            String p = "Soru " + i + ": ";
            if (blank(q.getId()) || !ids.add(q.getId())) errors.add(p + "benzersiz id gerekli");
            if (q.getType() == null) { errors.add(p + "tip zorunlu"); continue; }
            if (blank(q.getPrompt())) errors.add(p + "soru metni zorunlu");
            if (q.getPoints() <= 0) errors.add(p + "puan pozitif olmalı");
            switch (q.getType()) {
                case SINGLE_CHOICE, IMAGE_CHOICE -> {
                    if (q.getOptions().size() < 2) errors.add(p + "en az 2 şık");
                    if (q.getCorrectOptionIds().size() != 1) errors.add(p + "tam olarak 1 doğru şık");
                    checkOptionRefs(q, errors, p);
                    if (q.getType() == QuestionType.IMAGE_CHOICE && q.getOptions().stream().anyMatch(o -> blank(o.imageUrl())))
                        errors.add(p + "tüm şıklarda görsel olmalı");
                }
                case MULTIPLE_CHOICE -> {
                    if (q.getOptions().size() < 2) errors.add(p + "en az 2 şık");
                    if (q.getCorrectOptionIds().isEmpty()) errors.add(p + "en az 1 doğru şık");
                    checkOptionRefs(q, errors, p);
                }
                case TRUE_FALSE -> { if (q.getCorrectBoolean() == null) errors.add(p + "doğru/yanlış cevabı zorunlu"); }
                case SHORT_TEXT -> { if (q.getAcceptedAnswers().isEmpty()) errors.add(p + "kabul edilen cevap zorunlu"); }
                case ESSAY -> { /* graded manually */ }
                case FILL_BLANKS -> {
                    if (q.getBlanks().isEmpty()) errors.add(p + "en az 1 boşluk");
                    for (Question.Blank b : q.getBlanks()) {
                        if (!q.getPrompt().contains("{{" + b.id() + "}}")) errors.add(p + "metinde {{" + b.id() + "}} yok");
                        if (b.acceptedAnswers() == null || b.acceptedAnswers().isEmpty()) errors.add(p + "boşluk " + b.id() + " cevapsız");
                    }
                }
                case NUMERIC -> { if (q.getNumericAnswer() == null) errors.add(p + "sayısal cevap zorunlu"); }
                case SLIDER -> {
                    if (q.getSliderMin() == null || q.getSliderMax() == null || q.getSliderAnswer() == null
                            || q.getSliderMin() >= q.getSliderMax()
                            || q.getSliderAnswer() < q.getSliderMin() || q.getSliderAnswer() > q.getSliderMax())
                        errors.add(p + "slider aralığı ve cevabı tutarlı olmalı");
                }
                case MATCHING -> { if (q.getPairs().size() < 2) errors.add(p + "en az 2 eşleşme çifti"); }
                case ORDERING -> { if (q.getItems().size() < 2) errors.add(p + "en az 2 öğe"); }
                case CATEGORIZE -> {
                    if (q.getBuckets().size() < 2) errors.add(p + "en az 2 grup");
                    Set<String> buckets = new HashSet<>();
                    q.getBuckets().forEach(b -> buckets.add(b.id()));
                    if (q.getItems().isEmpty() || q.getItems().stream().anyMatch(it -> !buckets.contains(it.bucketId())))
                        errors.add(p + "her öğe geçerli bir gruba atanmalı");
                }
                case HOTSPOT -> {
                    if (q.getMedia() == null || blank(q.getMedia().url())) errors.add(p + "görsel zorunlu");
                    Question.Hotspot h = q.getHotspot();
                    if (h == null || h.x() < 0 || h.y() < 0 || h.width() <= 0 || h.height() <= 0
                            || h.x() + h.width() > 1.0001 || h.y() + h.height() > 1.0001)
                        errors.add(p + "geçerli bir işaret bölgesi (0..1) zorunlu");
                }
            }
        }
        return errors;
    }

    private static void checkOptionRefs(Question q, List<String> errors, String p) {
        Set<String> optionIds = new HashSet<>();
        q.getOptions().forEach(o -> optionIds.add(o.id()));
        if (!optionIds.containsAll(q.getCorrectOptionIds())) errors.add(p + "doğru şık id'si şıklarda yok");
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
