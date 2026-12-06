package com.quizverse.catalog.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * A polymorphic question stored as a sub-document of {@link Quiz}. Only the fields relevant to its
 * {@link QuestionType} are filled — this flexibility is the main reason the catalog uses MongoDB.
 * Fields marked (secret) are answer-key data and never leave the backend.
 */
public class Question {

    public record Option(String id, String text, String imageUrl) { }
    public record Pair(String id, String left, String right) { }
    /** ORDERING items are stored in the correct order; CATEGORIZE items carry their bucketId (secret). */
    public record Item(String id, String text, String bucketId) { }
    public record Bucket(String id, String name) { }
    public record Blank(String id, List<String> acceptedAnswers) { }
    /** Relative rectangle (0..1) on the question image. */
    public record Hotspot(double x, double y, double width, double height) { }
    public record Media(String type, String url) { }

    private String id;
    private QuestionType type;
    private String prompt;
    private Media media;
    private String codeSnippet;
    private String codeLanguage;
    private double points = 10;
    private double negativePoints;
    private String hint;
    private String explanation;

    private List<Option> options = new ArrayList<>();
    private List<String> correctOptionIds = new ArrayList<>();   // (secret)
    private Boolean correctBoolean;                               // (secret)
    private List<String> acceptedAnswers = new ArrayList<>();     // (secret)
    private List<Blank> blanks = new ArrayList<>();               // (secret answers)
    private Double numericAnswer;                                 // (secret)
    private Double tolerance;                                     // (secret)
    private Double sliderMin;
    private Double sliderMax;
    private Double sliderStep;
    private Double sliderAnswer;                                  // (secret)
    private List<Pair> pairs = new ArrayList<>();
    private List<Item> items = new ArrayList<>();
    private List<Bucket> buckets = new ArrayList<>();
    private Hotspot hotspot;                                      // (secret)

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public QuestionType getType() { return type; }
    public void setType(QuestionType type) { this.type = type; }
    public String getPrompt() { return prompt; }
    public void setPrompt(String prompt) { this.prompt = prompt; }
    public Media getMedia() { return media; }
    public void setMedia(Media media) { this.media = media; }
    public String getCodeSnippet() { return codeSnippet; }
    public void setCodeSnippet(String codeSnippet) { this.codeSnippet = codeSnippet; }
    public String getCodeLanguage() { return codeLanguage; }
    public void setCodeLanguage(String codeLanguage) { this.codeLanguage = codeLanguage; }
    public double getPoints() { return points; }
    public void setPoints(double points) { this.points = points; }
    public double getNegativePoints() { return negativePoints; }
    public void setNegativePoints(double negativePoints) { this.negativePoints = negativePoints; }
    public String getHint() { return hint; }
    public void setHint(String hint) { this.hint = hint; }
    public String getExplanation() { return explanation; }
    public void setExplanation(String explanation) { this.explanation = explanation; }
    public List<Option> getOptions() { return options; }
    public void setOptions(List<Option> options) { this.options = options; }
    public List<String> getCorrectOptionIds() { return correctOptionIds; }
    public void setCorrectOptionIds(List<String> correctOptionIds) { this.correctOptionIds = correctOptionIds; }
    public Boolean getCorrectBoolean() { return correctBoolean; }
    public void setCorrectBoolean(Boolean correctBoolean) { this.correctBoolean = correctBoolean; }
    public List<String> getAcceptedAnswers() { return acceptedAnswers; }
    public void setAcceptedAnswers(List<String> acceptedAnswers) { this.acceptedAnswers = acceptedAnswers; }
    public List<Blank> getBlanks() { return blanks; }
    public void setBlanks(List<Blank> blanks) { this.blanks = blanks; }
    public Double getNumericAnswer() { return numericAnswer; }
    public void setNumericAnswer(Double numericAnswer) { this.numericAnswer = numericAnswer; }
    public Double getTolerance() { return tolerance; }
    public void setTolerance(Double tolerance) { this.tolerance = tolerance; }
    public Double getSliderMin() { return sliderMin; }
    public void setSliderMin(Double sliderMin) { this.sliderMin = sliderMin; }
    public Double getSliderMax() { return sliderMax; }
    public void setSliderMax(Double sliderMax) { this.sliderMax = sliderMax; }
    public Double getSliderStep() { return sliderStep; }
    public void setSliderStep(Double sliderStep) { this.sliderStep = sliderStep; }
    public Double getSliderAnswer() { return sliderAnswer; }
    public void setSliderAnswer(Double sliderAnswer) { this.sliderAnswer = sliderAnswer; }
    public List<Pair> getPairs() { return pairs; }
    public void setPairs(List<Pair> pairs) { this.pairs = pairs; }
    public List<Item> getItems() { return items; }
    public void setItems(List<Item> items) { this.items = items; }
    public List<Bucket> getBuckets() { return buckets; }
    public void setBuckets(List<Bucket> buckets) { this.buckets = buckets; }
    public Hotspot getHotspot() { return hotspot; }
    public void setHotspot(Hotspot hotspot) { this.hotspot = hotspot; }
}
