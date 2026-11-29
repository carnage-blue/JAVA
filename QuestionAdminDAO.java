package com.pathfinder.dao;

import com.pathfinder.database.DBConnection;
import java.sql.*;
import java.util.*;

/** Admin CRUD for assessment questions and their MCQ options. */
public class QuestionAdminDAO {
  public String[] details(long id) throws SQLException {
    String q="SELECT question_text,COALESCE(explanation,''),rating_min,rating_max FROM assessment_questions WHERE question_id=?";
    try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(q)){p.setLong(1,id);try(ResultSet r=p.executeQuery()){if(!r.next())throw new SQLException("Question not found.");return new String[]{r.getString(1),r.getString(2),r.getString(3),r.getString(4)};}}
  }
  public List<String[]> list() throws SQLException {
    List<String[]> out=new ArrayList<>();
    String q="SELECT question_id,question_type,difficulty,question_text,is_active FROM assessment_questions ORDER BY question_id DESC";
    try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(q);ResultSet r=p.executeQuery()){
      while(r.next())out.add(new String[]{r.getString(1),r.getString(2),r.getString(3),r.getString(4),r.getBoolean(5)?"ACTIVE":"INACTIVE"});
    } return out;
  }
  public long save(Long id,String type,String difficulty,String question,String explanation,Integer min,Integer max,List<String> options,int correctIndex) throws SQLException {
    if(question==null||question.isBlank())throw new IllegalArgumentException("Question text is required.");
    if("MCQ".equals(type)&&(options==null||options.size()<2||correctIndex<0||correctIndex>=options.size()))throw new IllegalArgumentException("MCQ needs at least two options and one correct answer.");
    if("RATING".equals(type)&&(min==null||max==null||min<0||max<=min||max>10))throw new IllegalArgumentException("Invalid rating range.");
    try(Connection c=DBConnection.getConnection()){
      c.setAutoCommit(false);
      try {
        long qid;
        if(id==null){try(PreparedStatement p=c.prepareStatement("INSERT INTO assessment_questions(question_text,question_type,difficulty,rating_min,rating_max,explanation) VALUES(?,?,?,?,?,?)",Statement.RETURN_GENERATED_KEYS)){
          bind(p,type,difficulty,question,explanation,min,max);p.executeUpdate();try(ResultSet k=p.getGeneratedKeys()){k.next();qid=k.getLong(1);}}
        }else{qid=id;try(PreparedStatement p=c.prepareStatement("UPDATE assessment_questions SET question_text=?,question_type=?,difficulty=?,rating_min=?,rating_max=?,explanation=? WHERE question_id=?")){
          p.setString(1,question.trim());p.setString(2,type);p.setString(3,difficulty);if(min==null)p.setNull(4,Types.TINYINT);else p.setInt(4,min);if(max==null)p.setNull(5,Types.TINYINT);else p.setInt(5,max);p.setString(6,explanation);p.setLong(7,id);p.executeUpdate();}}
        try(PreparedStatement d=c.prepareStatement("DELETE FROM assessment_options WHERE question_id=?")){d.setLong(1,qid);d.executeUpdate();}
        if("MCQ".equals(type))try(PreparedStatement p=c.prepareStatement("INSERT INTO assessment_options(question_id,option_text,is_correct,score_value,display_order) VALUES(?,?,?,?,?)")){
          for(int i=0;i<options.size();i++){if(options.get(i)==null||options.get(i).isBlank())throw new IllegalArgumentException("Option text cannot be blank.");p.setLong(1,qid);p.setString(2,options.get(i).trim());p.setBoolean(3,i==correctIndex);p.setBigDecimal(4,i==correctIndex?java.math.BigDecimal.ONE:java.math.BigDecimal.ZERO);p.setInt(5,i+1);p.addBatch();}p.executeBatch();}
        c.commit();
        return qid;
      }catch(Exception ex){c.rollback();if(ex instanceof SQLException se)throw se;if(ex instanceof RuntimeException re)throw re;throw new SQLException(ex);}
    }
  }
  private void bind(PreparedStatement p,String type,String difficulty,String question,String explanation,Integer min,Integer max)throws SQLException{p.setString(1,question.trim());p.setString(2,type);p.setString(3,difficulty);if(min==null)p.setNull(4,Types.TINYINT);else p.setInt(4,min);if(max==null)p.setNull(5,Types.TINYINT);else p.setInt(5,max);p.setString(6,explanation);}
  public List<String[]> categories()throws SQLException{List<String[]> a=new ArrayList<>();try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("SELECT assessment_category_id,category_name FROM assessment_categories WHERE is_active=TRUE ORDER BY category_name");ResultSet r=p.executeQuery()){while(r.next())a.add(new String[]{r.getString(1),r.getString(2)});}return a;}
  public List<Long> mappedCategories(long id)throws SQLException{List<Long>a=new ArrayList<>();try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("SELECT assessment_category_id FROM question_category_mapping WHERE question_id=?")){p.setLong(1,id);try(ResultSet r=p.executeQuery()){while(r.next())a.add(r.getLong(1));}}return a;}
  public void setCategories(long id,List<Long> categoryIds)throws SQLException{try(Connection c=DBConnection.getConnection()){c.setAutoCommit(false);try{try(PreparedStatement d=c.prepareStatement("DELETE FROM question_category_mapping WHERE question_id=?")){d.setLong(1,id);d.executeUpdate();}try(PreparedStatement p=c.prepareStatement("INSERT INTO question_category_mapping(question_id,assessment_category_id) VALUES(?,?)")){for(Long cat:categoryIds){p.setLong(1,id);p.setLong(2,cat);p.addBatch();}p.executeBatch();}c.commit();}catch(SQLException e){c.rollback();throw e;}}}
  public void delete(long id)throws SQLException{try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("DELETE FROM assessment_questions WHERE question_id=?")){p.setLong(1,id);p.executeUpdate();}}
  public void setActive(long id,boolean active)throws SQLException{try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("UPDATE assessment_questions SET is_active=? WHERE question_id=?")){p.setBoolean(1,active);p.setLong(2,id);p.executeUpdate();}}
  public List<String[]> options(long id)throws SQLException{List<String[]> a=new ArrayList<>();try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("SELECT option_text,is_correct FROM assessment_options WHERE question_id=? ORDER BY display_order")){p.setLong(1,id);try(ResultSet r=p.executeQuery()){while(r.next())a.add(new String[]{r.getString(1),String.valueOf(r.getBoolean(2))});}}return a;}
}
