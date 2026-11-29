package com.pathfinder.dao;
import com.pathfinder.database.DBConnection; import java.sql.*; import java.util.*;
public class RecommendationDAO {
 public long generate(long uid)throws SQLException{
  try(Connection c=DBConnection.getConnection()){c.setAutoCommit(false);try{
   Long attempt=null;double assessment=0;try(PreparedStatement p=c.prepareStatement("SELECT attempt_id,percentage FROM assessment_attempts WHERE user_id=? AND status='COMPLETED' ORDER BY completed_at DESC LIMIT 1")){p.setLong(1,uid);try(ResultSet r=p.executeQuery()){if(r.next()){attempt=r.getLong(1);assessment=r.getDouble(2);}}}
   if(attempt==null)throw new SQLException("Complete an assessment before generating recommendations.");
   Map<Long,String> studentSkills=new HashMap<>();try(PreparedStatement p=c.prepareStatement("SELECT skill_id,self_assessed_level FROM student_skills WHERE user_id=?")){p.setLong(1,uid);try(ResultSet r=p.executeQuery()){while(r.next())studentSkills.put(r.getLong(1),r.getString(2));}}
   Set<Long> studentInterests=new HashSet<>();try(PreparedStatement p=c.prepareStatement("SELECT interest_id FROM student_interests WHERE user_id=?")){p.setLong(1,uid);try(ResultSet r=p.executeQuery()){while(r.next())studentInterests.add(r.getLong(1));}}
   String education="",goal="";Long targetCareerCategory=null;try(PreparedStatement p=c.prepareStatement("SELECT COALESCE(education_level,''),COALESCE(career_goal,''),target_career_category_id FROM student_profiles WHERE user_id=?")){p.setLong(1,uid);try(ResultSet r=p.executeQuery()){if(r.next()){education=r.getString(1);goal=r.getString(2);long category=r.getLong(3);if(!r.wasNull())targetCareerCategory=category;}}}
   long session;try(PreparedStatement p=c.prepareStatement("INSERT INTO recommendation_sessions(user_id,based_on_attempt_id,algorithm_version) VALUES(?,?,'1.2')",Statement.RETURN_GENERATED_KEYS)){p.setLong(1,uid);p.setLong(2,attempt);p.executeUpdate();try(ResultSet r=p.getGeneratedKeys()){r.next();session=r.getLong(1);}}
   String careers="SELECT career_id,career_name,COALESCE(education_requirements,''),COALESCE(description,''),COALESCE(minimum_education_level,'ANY'),category_id FROM careers WHERE is_active=1";
   List<double[]> scores=new ArrayList<>();Map<Long,String[]> details=new HashMap<>();Map<Long,String[]> snapshots=new HashMap<>();
   try(PreparedStatement p=c.prepareStatement(careers);ResultSet r=p.executeQuery()){while(r.next()){
    long cid=r.getLong(1);String name=r.getString(2),req=r.getString(3),minimumEducation=r.getString(5);long careerCategoryValue=r.getLong(6);Long careerCategory=r.wasNull()?null:careerCategoryValue;details.put(cid,new String[]{name,r.getString(4)});
    double skill=0,interest=0;List<String> strengths=new ArrayList<>(),gaps=new ArrayList<>();
    try(PreparedStatement s=c.prepareStatement("SELECT cs.skill_id,sk.skill_name,cs.required_level,cs.importance_weight,COALESCE(CASE WHEN ss.verification_status='VERIFIED' THEN ss.verified_level ELSE ss.self_assessed_level END,'') FROM career_skills cs JOIN skills sk ON sk.skill_id=cs.skill_id LEFT JOIN student_skills ss ON ss.skill_id=cs.skill_id AND ss.user_id=? WHERE cs.career_id=?")){s.setLong(1,uid);s.setLong(2,cid);try(ResultSet x=s.executeQuery()){double w=0,got=0;while(x.next()){double weight=x.getDouble(4);w+=weight;String skillName=x.getString(2),have=x.getString(5),need=x.getString(3);int h=level(have),n=level(need);got+=weight*(h==0?0:Math.min(1.0,(double)h/Math.max(1,n)));if(h>=n&&h>0)strengths.add(skillName+" ("+have+")");else gaps.add(skillName+" (required: "+need+", current: "+(have.isBlank()?"Not selected":have)+")");}skill=w==0?50:got/w*100;}}
    try(PreparedStatement s=c.prepareStatement("SELECT ci.interest_id,ci.importance_weight FROM career_interests ci WHERE ci.career_id=?")){s.setLong(1,cid);try(ResultSet x=s.executeQuery()){double w=0,g=0;while(x.next()){double z=x.getDouble(2);w+=z;if(studentInterests.contains(x.getLong(1)))g+=z;}interest=w==0?50:g/w*100;}}
    double educationScore=educationLevelMatch(minimumEducation,education,req);
    double goalScore=targetCareerCategory==null?goalKeywordMatch(c,cid,goal):(careerCategory!=null&&careerCategory.equals(targetCareerCategory)?100.0:0.0);
    double edu=(educationScore*0.70)+(goalScore*0.30);
    double total=skill*.35+interest*.25+assessment*.25+edu*.15;scores.add(new double[]{cid,total,skill,interest,assessment,edu});snapshots.put(cid,new String[]{jsonArray(strengths),jsonArray(gaps)});
   }}
   scores.sort((a,b)->Double.compare(b[1],a[1]));int rank=0;for(double[] a:scores){rank++;String name=details.get((long)a[0])[0];String[] snapshot=snapshots.getOrDefault((long)a[0],new String[]{"[]","[]"});String strengths=snapshot[0],gaps=snapshot[1];
    String ins="INSERT INTO recommendation_results(recommendation_session_id,career_id,career_name_snapshot,match_percentage,skill_match_score,interest_match_score,assessment_match_score,education_goal_match_score,rank_position,strengths_snapshot,skill_gaps_snapshot) VALUES(?,?,?,?,?,?,?,?,?,?,?)";
    try(PreparedStatement p=c.prepareStatement(ins)){p.setLong(1,session);p.setLong(2,(long)a[0]);p.setString(3,name);for(int i=1;i<=5;i++)p.setDouble(3+i,a[i]);p.setInt(9,rank);p.setString(10,strengths);p.setString(11,gaps);p.executeUpdate();}
   }
   c.commit();return session;
  }catch(Exception e){c.rollback();if(e instanceof SQLException se)throw se;throw new SQLException(e);}finally{c.setAutoCommit(true);}}
 }
 // Education uses an explicit ordered level model; free-text legacy values are normalized to levels.
 private double educationLevelMatch(String minimum,String student,String legacyRequirement){
  int required=educationRank(minimum);if(required==0&&!normalize(legacyRequirement).isBlank())required=educationRank(legacyRequirement);
  int actual=educationRank(student);if(required==0||actual==0)return 50.0;return actual>=required?100.0:Math.max(0.0,100.0-(required-actual)*25.0);
 }
 private int educationRank(String value){String v=normalize(value);if(v.isBlank()||v.equals("any"))return 0;if(v.contains("doctor")||v.contains("phd"))return 6;if(v.contains("master")||v.contains("msc")||v.contains("mba"))return 5;if(v.contains("bachelor")||v.contains("undergraduate")||v.contains("honours")||v.equals("bsc"))return 4;if(v.contains("diploma"))return 3;if(v.contains("higher secondary")||v.contains("hsc")||v.contains("college"))return 2;if(v.contains("secondary")||v.contains("ssc")||v.contains("school"))return 1;return 0;}
 // Admin-curated career goal keywords replace unstructured career-name keyword guessing.
 private double goalKeywordMatch(Connection c,long careerId,String goal)throws SQLException{
  Set<String> terms=tokens(normalize(goal));if(terms.isEmpty())return 50.0;Set<String> curated=new HashSet<>();
  try(PreparedStatement p=c.prepareStatement("SELECT goal_keyword FROM career_goal_keywords WHERE career_id=?")){p.setLong(1,careerId);try(ResultSet r=p.executeQuery()){while(r.next())curated.addAll(tokens(normalize(r.getString(1))));}}
  if(curated.isEmpty())return 50.0;Set<String> overlap=new HashSet<>(terms);overlap.retainAll(curated);return 100.0*overlap.size()/Math.max(1,terms.size());
 }
 private String normalize(String s){return s==null?"":s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+"," ").trim();}
 private Set<String> tokens(String s){Set<String> out=new HashSet<>();for(String t:s.split("\\s+"))if(t.length()>2)out.add(t);return out;}
 private int level(String s){return switch(s==null?"":s){case "BEGINNER"->1;case "INTERMEDIATE"->2;case "ADVANCED"->3;case "EXPERT"->4;default->0;};}
 private String jsonArray(List<String> values){StringJoiner j=new StringJoiner(",","[","]");for(String v:values)j.add("\""+v.replace("\\","\\\\").replace("\"","\\\"").replace("\n"," ").replace("\r"," ")+"\"");return j.toString();}
 public List<String[]> latest(long uid)throws SQLException{List<String[]> a=new ArrayList<>();String q="SELECT rr.rank_position,rr.career_name_snapshot,rr.match_percentage,rr.skill_match_score,rr.interest_match_score,rr.assessment_match_score,rr.education_goal_match_score FROM recommendation_results rr JOIN recommendation_sessions rs ON rs.recommendation_session_id=rr.recommendation_session_id WHERE rs.user_id=? AND rs.recommendation_session_id=(SELECT MAX(recommendation_session_id) FROM recommendation_sessions WHERE user_id=?) ORDER BY rr.rank_position";try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(q)){p.setLong(1,uid);p.setLong(2,uid);try(ResultSet r=p.executeQuery()){while(r.next())a.add(new String[]{r.getString(1),r.getString(2),String.format("%.1f%%",r.getDouble(3)),String.format("%.1f",r.getDouble(4)),String.format("%.1f",r.getDouble(5)),String.format("%.1f",r.getDouble(6)),String.format("%.1f",r.getDouble(7))});}}return a;}
 public String[] skillGapDetails(long uid,int rank)throws SQLException{String q="SELECT rr.career_name_snapshot,COALESCE(rr.strengths_snapshot,'[]'),COALESCE(rr.skill_gaps_snapshot,'[]') FROM recommendation_results rr JOIN recommendation_sessions rs ON rs.recommendation_session_id=rr.recommendation_session_id WHERE rs.user_id=? AND rs.recommendation_session_id=(SELECT MAX(recommendation_session_id) FROM recommendation_sessions WHERE user_id=?) AND rr.rank_position=?";try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(q)){p.setLong(1,uid);p.setLong(2,uid);p.setInt(3,rank);try(ResultSet r=p.executeQuery()){if(r.next())return new String[]{r.getString(1),r.getString(2),r.getString(3)};}}throw new SQLException("Recommendation result not found. Refresh the results first.");}

}
