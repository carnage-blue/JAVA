package com.pathfinder.dao;

import com.pathfinder.database.DBConnection;
import com.pathfinder.model.AssessmentQuestion;

import java.sql.*;
import java.util.*;

public class AssessmentDAO {
    public List<AssessmentQuestion> loadAssessment() throws SQLException {
        List<AssessmentQuestion> out = new ArrayList<>();
        String sql = "SELECT question_id,question_text,question_type,difficulty,explanation,rating_min,rating_max "
                + "FROM ((SELECT question_id,question_text,question_type,difficulty,explanation,rating_min,rating_max FROM assessment_questions WHERE is_active=1 AND difficulty='EASY' ORDER BY RAND() LIMIT 8) "
                + "UNION ALL (SELECT question_id,question_text,question_type,difficulty,explanation,rating_min,rating_max FROM assessment_questions WHERE is_active=1 AND difficulty='MEDIUM' ORDER BY RAND() LIMIT 8) "
                + "UNION ALL (SELECT question_id,question_text,question_type,difficulty,explanation,rating_min,rating_max FROM assessment_questions WHERE is_active=1 AND difficulty='HARD' ORDER BY RAND() LIMIT 4)) selected_questions ORDER BY RAND()";
        try (Connection c = DBConnection.getConnection(); PreparedStatement p = c.prepareStatement(sql); ResultSet r = p.executeQuery()) {
            while (r.next()) {
                long id = r.getLong("question_id");
                Integer ratingMin = nullableInt(r, "rating_min");
                Integer ratingMax = nullableInt(r, "rating_max");
                List<AssessmentQuestion.Option> options = new ArrayList<>();
                if ("MCQ".equals(r.getString("question_type"))) {
                    try (PreparedStatement op = c.prepareStatement("SELECT option_id,option_text,is_correct,score_value FROM assessment_options WHERE question_id=? ORDER BY display_order")) {
                        op.setLong(1, id);
                        try (ResultSet x = op.executeQuery()) {
                            while (x.next()) options.add(new AssessmentQuestion.Option(x.getLong(1), x.getString(2), x.getBoolean(3), x.getDouble(4)));
                        }
                    }
                }
                out.add(new AssessmentQuestion(id, r.getString("question_text"), r.getString("question_type"),
                        r.getString("difficulty"), r.getString("explanation"), ratingMin, ratingMax, options));
            }
        }
        if (out.size() < 20) {
            String placeholders = String.join(",", Collections.nCopies(out.size(), "?"));
            String fallback = "SELECT question_id,question_text,question_type,difficulty,explanation,rating_min,rating_max FROM assessment_questions WHERE is_active=1"
                    + (out.isEmpty() ? "" : " AND question_id NOT IN (" + placeholders + ")") + " ORDER BY RAND() LIMIT ?";
            try (Connection c = DBConnection.getConnection(); PreparedStatement p = c.prepareStatement(fallback)) {
                int index = 1;
                for (AssessmentQuestion q : out) p.setLong(index++, q.id());
                p.setInt(index, 20 - out.size());
                try (ResultSet r = p.executeQuery()) {
                    while (r.next()) {
                        long id = r.getLong("question_id");
                        Integer min = nullableInt(r, "rating_min"), max = nullableInt(r, "rating_max");
                        List<AssessmentQuestion.Option> options = new ArrayList<>();
                        if ("MCQ".equals(r.getString("question_type"))) try (PreparedStatement op = c.prepareStatement("SELECT option_id,option_text,is_correct,score_value FROM assessment_options WHERE question_id=? ORDER BY display_order")) {
                            op.setLong(1, id); try (ResultSet x = op.executeQuery()) { while (x.next()) options.add(new AssessmentQuestion.Option(x.getLong(1), x.getString(2), x.getBoolean(3), x.getDouble(4))); }
                        }
                        out.add(new AssessmentQuestion(id, r.getString("question_text"), r.getString("question_type"), r.getString("difficulty"), r.getString("explanation"), min, max, options));
                    }
                }
            }
        }
        if (out.size() < 20) {
            throw new SQLException("The assessment requires 20 unique active questions. Only " + out.size()
                    + " are currently available. Ask the Admin to add at least " + (20 - out.size()) + " more active question(s).");
        }
        return out;
    }

    private Integer nullableInt(ResultSet r, String column) throws SQLException {
        int value = r.getInt(column);
        return r.wasNull() ? null : value;
    }

    public long submit(long userId, List<AssessmentQuestion> questions, Map<Long, String> answers) throws SQLException {
        try (Connection c = DBConnection.getConnection()) {
            c.setAutoCommit(false);
            try {
                // Serialize attempts for this account so concurrent app sessions cannot allocate the same attempt number.
                try (PreparedStatement lock = c.prepareStatement("SELECT user_id FROM users WHERE user_id=? FOR UPDATE")) {
                    lock.setLong(1, userId);
                    try (ResultSet locked = lock.executeQuery()) { if (!locked.next()) throw new SQLException("Student account not found."); }
                }
                int attemptNo;
                try (PreparedStatement p = c.prepareStatement("SELECT COALESCE(MAX(attempt_number),0)+1 FROM assessment_attempts WHERE user_id=?")) {
                    p.setLong(1, userId);
                    try (ResultSet r = p.executeQuery()) { r.next(); attemptNo = r.getInt(1); }
                }
                long attemptId;
                try (PreparedStatement p = c.prepareStatement("INSERT INTO assessment_attempts(user_id,attempt_number,status) VALUES(?,?,'IN_PROGRESS')", Statement.RETURN_GENERATED_KEYS)) {
                    p.setLong(1, userId); p.setInt(2, attemptNo); p.executeUpdate();
                    try (ResultSet r = p.getGeneratedKeys()) { if (!r.next()) throw new SQLException("Could not create assessment attempt."); attemptId = r.getLong(1); }
                }

                double total = 0, max = 0;
                int correct = 0, incorrect = 0, unanswered = 0;
                Map<Long, double[]> categoryTotals = new LinkedHashMap<>();
                String insert = "INSERT INTO assessment_answers(attempt_id,question_id,selected_option_id,answer_value,question_snapshot,selected_answer_snapshot,correct_answer_snapshot,explanation_snapshot,category_snapshot,is_correct,score_awarded,max_score,answered_at) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,IF(? IS NULL,NULL,NOW()))";

                for (AssessmentQuestion question : questions) {
                    String answer = answers.get(question.id());
                    boolean isCorrect = false;
                    double score = 0, possible;
                    String selected = null, correctText = null;
                    Long optionId = null;
                    Double rating = null;

                    if ("MCQ".equals(question.type())) {
                        possible = question.options().stream().mapToDouble(AssessmentQuestion.Option::score).max().orElse(1);
                        for (var option : question.options()) if (option.correct()) correctText = option.text();
                        if (answer != null) {
                            long selectedId;
                            try { selectedId = Long.parseLong(answer); }
                            catch (NumberFormatException ex) { throw new SQLException("Invalid option selected for question " + question.id(), ex); }
                            boolean found = false;
                            for (var option : question.options()) if (option.id() == selectedId) {
                                found = true; selected = option.text(); optionId = selectedId; score = option.score(); isCorrect = option.correct(); break;
                            }
                            if (!found) throw new SQLException("Selected option does not belong to question " + question.id());
                        }
                    } else {
                        int min = question.ratingMin() == null ? 1 : question.ratingMin();
                        int maxRating = question.ratingMax() == null ? 5 : question.ratingMax();
                        possible = maxRating;
                        if (answer != null) {
                            try { rating = Double.parseDouble(answer); }
                            catch (NumberFormatException ex) { throw new SQLException("Invalid rating for question " + question.id(), ex); }
                            if (rating < min || rating > maxRating || rating != Math.rint(rating))
                                throw new SQLException("Rating is outside the allowed range for question " + question.id());
                            selected = answer;
                            score = rating;
                            isCorrect = rating >= Math.ceil(min + (maxRating - min) * 0.75);
                        }
                    }

                    if (answer == null) unanswered++;
                    else if ("MCQ".equals(question.type())) { if (isCorrect) correct++; else incorrect++; }
                    total += score; max += possible;

                    try (PreparedStatement cp = c.prepareStatement("SELECT assessment_category_id FROM question_category_mapping WHERE question_id=?")) {
                        cp.setLong(1, question.id());
                        try (ResultSet cr = cp.executeQuery()) {
                            while (cr.next()) {
                                double[] agg = categoryTotals.computeIfAbsent(cr.getLong(1), key -> new double[2]);
                                agg[0] += score; agg[1] += possible;
                            }
                        }
                    }

                    String snapshot = "{\"text\":\"" + jsonEscape(question.text()) + "\",\"type\":\"" + jsonEscape(question.type())
                            + "\",\"difficulty\":\"" + jsonEscape(question.difficulty()) + "\",\"rating_min\":"
                            + (question.ratingMin() == null ? "null" : question.ratingMin()) + ",\"rating_max\":"
                            + (question.ratingMax() == null ? "null" : question.ratingMax()) + "}";
                    String categorySnapshot = categorySnapshot(c, question.id());
                    try (PreparedStatement p = c.prepareStatement(insert)) {
                        int i = 1;
                        p.setLong(i++, attemptId); p.setLong(i++, question.id());
                        if (optionId == null) p.setNull(i++, Types.BIGINT); else p.setLong(i++, optionId);
                        if (rating == null) p.setNull(i++, Types.DECIMAL); else p.setDouble(i++, rating);
                        p.setString(i++, snapshot); p.setString(i++, selected); p.setString(i++, correctText);
                        p.setString(i++, question.explanation()); p.setString(i++, categorySnapshot);
                        if (answer == null || "RATING".equals(question.type())) p.setNull(i++, Types.BOOLEAN); else p.setBoolean(i++, isCorrect);
                        p.setDouble(i++, score); p.setDouble(i++, possible); p.setString(i, answer); p.executeUpdate();
                    }
                }

                double percentage = max == 0 ? 0 : total / max * 100;
                try (PreparedStatement p = c.prepareStatement("UPDATE assessment_attempts SET status='COMPLETED',total_score=?,max_score=?,percentage=?,correct_count=?,incorrect_count=?,unanswered_count=?,completed_at=NOW() WHERE attempt_id=?")) {
                    p.setDouble(1, total); p.setDouble(2, max); p.setDouble(3, percentage); p.setInt(4, correct);
                    p.setInt(5, incorrect); p.setInt(6, unanswered); p.setLong(7, attemptId); p.executeUpdate();
                }
                try (PreparedStatement p = c.prepareStatement("INSERT INTO assessment_category_scores(attempt_id,assessment_category_id,total_score,max_score,percentage) VALUES(?,?,?,?,?)")) {
                    for (var entry : categoryTotals.entrySet()) {
                        double[] values = entry.getValue(); p.setLong(1, attemptId); p.setLong(2, entry.getKey());
                        p.setDouble(3, values[0]); p.setDouble(4, values[1]);
                        p.setDouble(5, values[1] == 0 ? 0 : values[0] / values[1] * 100); p.addBatch();
                    }
                    p.executeBatch();
                }
                c.commit();
                return attemptId;
            } catch (Exception ex) {
                c.rollback();
                if (ex instanceof SQLException sqlException) throw sqlException;
                throw new SQLException("Assessment submission failed.", ex);
            } finally { c.setAutoCommit(true); }
        }
    }


    private String categorySnapshot(Connection c, long questionId) throws SQLException {
        List<String> names = new ArrayList<>();
        String q = "SELECT ac.category_name FROM question_category_mapping qcm JOIN assessment_categories ac ON ac.assessment_category_id=qcm.assessment_category_id WHERE qcm.question_id=? ORDER BY ac.category_name";
        try (PreparedStatement p = c.prepareStatement(q)) { p.setLong(1, questionId); try (ResultSet r = p.executeQuery()) { while (r.next()) names.add(r.getString(1)); } }
        StringJoiner json = new StringJoiner(",", "[", "]"); for (String name : names) json.add("\"" + jsonEscape(name) + "\""); return json.toString();
    }

    private static String jsonEscape(String value) {
        if (value == null) return "";
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            switch (ch) {
                case '\\' -> out.append("\\\\"); case '"' -> out.append("\\\"");
                case '\b' -> out.append("\\b"); case '\f' -> out.append("\\f");
                case '\n' -> out.append("\\n"); case '\r' -> out.append("\\r"); case '\t' -> out.append("\\t");
                default -> { if (ch < 0x20) out.append(String.format(Locale.ROOT, "\\u%04x", (int) ch)); else out.append(ch); }
            }
        }
        return out.toString();
    }

    public List<String[]> categoryAnalysis(long userId) throws SQLException {
        List<String[]> rows = new ArrayList<>();
        String sql = "SELECT ac.category_name,ROUND(acs.total_score,2),ROUND(acs.max_score,2),ROUND(acs.percentage,2) FROM assessment_category_scores acs JOIN assessment_categories ac ON ac.assessment_category_id=acs.assessment_category_id JOIN assessment_attempts aa ON aa.attempt_id=acs.attempt_id WHERE aa.user_id=? AND aa.status='COMPLETED' AND aa.attempt_id=(SELECT attempt_id FROM assessment_attempts WHERE user_id=? AND status='COMPLETED' ORDER BY completed_at DESC LIMIT 1) ORDER BY ac.category_name";
        try (Connection c = DBConnection.getConnection(); PreparedStatement p = c.prepareStatement(sql)) {
            p.setLong(1, userId); p.setLong(2, userId); try (ResultSet r = p.executeQuery()) {
                while (r.next()) rows.add(new String[]{r.getString(1), r.getString(2), r.getString(3), r.getString(4)});
            }
        }
        return rows;
    }

    public List<String[]> answerReview(long userId) throws SQLException {
        List<String[]> rows = new ArrayList<>();
        String sql = "SELECT CAST(aa.question_snapshot AS CHAR),COALESCE(aa.selected_answer_snapshot,'Unanswered'),COALESCE(aa.correct_answer_snapshot,'N/A'),COALESCE(aa.explanation_snapshot,''),CAST(aa.category_snapshot AS CHAR),CASE WHEN aa.is_correct IS NULL THEN 'Not scored' WHEN aa.is_correct=1 THEN 'Correct' ELSE 'Incorrect' END,aa.score_awarded,aa.max_score FROM assessment_answers aa JOIN assessment_attempts at ON at.attempt_id=aa.attempt_id WHERE at.user_id=? AND at.status='COMPLETED' AND at.attempt_id=(SELECT attempt_id FROM assessment_attempts WHERE user_id=? AND status='COMPLETED' ORDER BY completed_at DESC LIMIT 1) ORDER BY aa.answer_id";
        try (Connection c = DBConnection.getConnection(); PreparedStatement p = c.prepareStatement(sql)) {
            p.setLong(1, userId); p.setLong(2, userId); try (ResultSet r = p.executeQuery()) {
                while (r.next()) rows.add(new String[]{r.getString(1), r.getString(2), r.getString(3), r.getString(4), r.getString(5), r.getString(6), r.getString(7), r.getString(8)});
            }
        }
        return rows;
    }

    public String latestResult(long userId) throws SQLException {
        String sql = "SELECT attempt_number,percentage,correct_count,incorrect_count,unanswered_count,completed_at FROM assessment_attempts WHERE user_id=? AND status='COMPLETED' ORDER BY completed_at DESC LIMIT 1";
        try (Connection c = DBConnection.getConnection(); PreparedStatement p = c.prepareStatement(sql)) {
            p.setLong(1, userId); try (ResultSet r = p.executeQuery()) {
                if (!r.next()) return "No completed assessment yet.";
                return String.format(Locale.ROOT, "Latest attempt #%d | Score: %.2f%% | Correct: %d | Incorrect: %d | Unanswered: %d | %s",
                        r.getInt(1), r.getDouble(2), r.getInt(3), r.getInt(4), r.getInt(5), r.getTimestamp(6));
            }
        }
    }
}
