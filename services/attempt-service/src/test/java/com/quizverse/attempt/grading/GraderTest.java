package com.quizverse.attempt.grading;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GraderTest {

    private static final ObjectMapper M = new ObjectMapper();
    private static final String ATTEMPT = "attempt-1";

    private static JsonNode j(String json) throws Exception {
        return M.readTree(json.replace('\'', '"'));
    }

    @Test
    void singleChoiceCorrectAndNegativeMarking() throws Exception {
        JsonNode q = j("{'type':'SINGLE_CHOICE','points':10,'negativePoints':2.5,'correctOptionIds':['b']}");
        assertThat(Grader.grade(q, j("{'optionId':'b'}"), ATTEMPT).earned()).isEqualTo(10);
        assertThat(Grader.grade(q, j("{'optionId':'a'}"), ATTEMPT).earned()).isEqualTo(-2.5);
        assertThat(Grader.grade(q, null, ATTEMPT).earned()).isZero();
    }

    @Test
    void multipleChoicePartialCreditPenalizesWrongPicks() throws Exception {
        JsonNode q = j("{'type':'MULTIPLE_CHOICE','points':15,'correctOptionIds':['a','c','d']}");
        assertThat(Grader.grade(q, j("{'optionIds':['a','c','d']}"), ATTEMPT).earned()).isEqualTo(15);
        assertThat(Grader.grade(q, j("{'optionIds':['a','c']}"), ATTEMPT).earned()).isEqualTo(10);
        assertThat(Grader.grade(q, j("{'optionIds':['a','b']}"), ATTEMPT).earned()).isZero();
    }

    @Test
    void shortTextIsCaseDiacriticAndTypoTolerant() throws Exception {
        JsonNode q = j("{'type':'SHORT_TEXT','points':10,'acceptedAnswers':['Mehmet Akif Ersoy']}");
        assertThat(Grader.grade(q, j("{'text':'mehmet akif ersoy'}"), ATTEMPT).correct()).isTrue();
        assertThat(Grader.grade(q, j("{'text':'Mehmet Akif Ersoi'}"), ATTEMPT).correct()).isTrue();
        assertThat(Grader.grade(q, j("{'text':'Namık Kemal'}"), ATTEMPT).correct()).isFalse();
        assertThat(Grader.textMatches("MERKÜR", j("['Merkur']"))).isTrue();
    }

    @Test
    void numericToleranceAndSliderProximity() throws Exception {
        JsonNode n = j("{'type':'NUMERIC','points':10,'numericAnswer':9.8,'tolerance':0.1}");
        assertThat(Grader.grade(n, j("{'value':9.85}"), ATTEMPT).correct()).isTrue();
        assertThat(Grader.grade(n, j("{'value':10.5}"), ATTEMPT).earned()).isZero();

        JsonNode s = j("{'type':'SLIDER','points':10,'sliderMin':1300,'sliderMax':1600,'sliderAnswer':1453,'tolerance':0}");
        assertThat(Grader.grade(s, j("{'value':1453}"), ATTEMPT).earned()).isEqualTo(10);
        double near = Grader.grade(s, j("{'value':1460}"), ATTEMPT).earned();
        assertThat(near).isBetween(9.0, 10.0);
        assertThat(Grader.grade(s, j("{'value':1300}"), ATTEMPT).earned()).isZero();
    }

    @Test
    void orderingAndMatchingUseOpaqueTokens() throws Exception {
        JsonNode o = j("{'type':'ORDERING','points':20,'items':[{'id':'i1'},{'id':'i2'},{'id':'i3'},{'id':'i4'}]}");
        String t1 = QuestionSanitizer.token(ATTEMPT, "i1"), t2 = QuestionSanitizer.token(ATTEMPT, "i2"),
                t3 = QuestionSanitizer.token(ATTEMPT, "i3"), t4 = QuestionSanitizer.token(ATTEMPT, "i4");
        assertThat(Grader.grade(o, M.readTree("{\"order\":[\"" + t1 + "\",\"" + t2 + "\",\"" + t3 + "\",\"" + t4 + "\"]}"), ATTEMPT).earned()).isEqualTo(20);
        assertThat(Grader.grade(o, M.readTree("{\"order\":[\"" + t2 + "\",\"" + t1 + "\",\"" + t3 + "\",\"" + t4 + "\"]}"), ATTEMPT).earned()).isEqualTo(10);
        // raw authored ids must NOT be accepted (they would reveal the answer)
        assertThat(Grader.grade(o, j("{'order':['i1','i2','i3','i4']}"), ATTEMPT).earned()).isZero();

        JsonNode m = j("{'type':'MATCHING','points':20,'pairs':[{'id':'p1'},{'id':'p2'}]}");
        String r1 = QuestionSanitizer.token(ATTEMPT, "p1"), r2 = QuestionSanitizer.token(ATTEMPT, "p2");
        assertThat(Grader.grade(m, M.readTree("{\"pairs\":{\"p1\":\"" + r1 + "\",\"p2\":\"" + r2 + "\"}}"), ATTEMPT).earned()).isEqualTo(20);
        assertThat(Grader.grade(m, M.readTree("{\"pairs\":{\"p1\":\"" + r2 + "\",\"p2\":\"" + r1 + "\"}}"), ATTEMPT).earned()).isZero();
    }

    @Test
    void categorizeHotspotFillBlanksAndEssay() throws Exception {
        JsonNode c = j("{'type':'CATEGORIZE','points':20,'items':[{'id':'a','bucketId':'k'},{'id':'b','bucketId':'g'}]}");
        assertThat(Grader.grade(c, j("{'assignments':{'a':'k','b':'k'}}"), ATTEMPT).earned()).isEqualTo(10);

        JsonNode h = j("{'type':'HOTSPOT','points':10,'hotspot':{'x':0.55,'y':0.32,'width':0.18,'height':0.36}}");
        assertThat(Grader.grade(h, j("{'x':0.64,'y':0.5}"), ATTEMPT).correct()).isTrue();
        assertThat(Grader.grade(h, j("{'x':0.2,'y':0.5}"), ATTEMPT).correct()).isFalse();

        JsonNode f = j("{'type':'FILL_BLANKS','points':10,'blanks':[{'id':'b1','acceptedAnswers':['extends']},{'id':'b2','acceptedAnswers':['implements']}]}");
        assertThat(Grader.grade(f, j("{'blanks':{'b1':'extends','b2':'interface'}}"), ATTEMPT).earned()).isEqualTo(5);

        JsonNode e = j("{'type':'ESSAY','points':20}");
        Grader.Grade g = Grader.grade(e, j("{'text':'uzun cevap'}"), ATTEMPT);
        assertThat(g.manual()).isTrue();
        assertThat(g.earned()).isZero();
    }

    @Test
    void sanitizerRemovesAnswerKey() throws Exception {
        JsonNode qs = j("[{'id':'x','type':'SINGLE_CHOICE','correctOptionIds':['a'],'explanation':'e','options':[{'id':'a','text':'A'},{'id':'b','text':'B'}]}," +
                "{'id':'y','type':'MATCHING','pairs':[{'id':'p1','left':'L','right':'R'}]}]");
        String out = QuestionSanitizer.sanitize(qs, ATTEMPT).toString();
        assertThat(out).doesNotContain("correctOptionIds").doesNotContain("explanation").doesNotContain("\"p1\",\"text\":\"R\"");
        // deterministic per attempt
        assertThat(QuestionSanitizer.sanitize(qs, ATTEMPT).toString()).isEqualTo(out);
    }
}
