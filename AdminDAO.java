package com.pathfinder.dao;
import com.pathfinder.database.DBConnection;
import java.sql.*;
import java.util.*;
public class AdminDAO {
    public Map<String,Integer> counts()throws SQLException{
        Map<String,Integer> m=new LinkedHashMap<>();String[] tables={"users","careers","skills","interests","assessment_questions","assessment_attempts","recommendation_sessions","learning_resources"};
        try(Connection c=DBConnection.getConnection();Statement s=c.createStatement()){for(String t:tables)try(ResultSet r=s.executeQuery("SELECT COUNT(*) FROM "+t)){r.next();m.put(t,r.getInt(1));}}return m;
    }
    public List<String[]> students()throws SQLException{
        List<String[]> out=new ArrayList<>();String q="SELECT u.user_id,u.full_name,u.email,u.account_status,u.created_at,COALESCE(p.education_level,'Not set') education FROM users u LEFT JOIN student_profiles p ON p.user_id=u.user_id WHERE u.role='STUDENT' ORDER BY u.created_at DESC";
        try(Connection c=DBConnection.getConnection();Statement s=c.createStatement();ResultSet r=s.executeQuery(q)){while(r.next())out.add(new String[]{r.getString("user_id"),r.getString("full_name"),r.getString("email"),r.getString("account_status"),r.getString("education"),r.getString("created_at")});}return out;
    }
    public void setStudentStatus(long id,boolean active)throws SQLException{
        try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("UPDATE users SET account_status=? WHERE user_id=? AND role='STUDENT'")){p.setString(1,active?"ACTIVE":"INACTIVE");p.setLong(2,id);p.executeUpdate();}
    }
    public List<String[]> pendingSuggestions()throws SQLException{
        List<String[]> out=new ArrayList<>();String q="SELECT s.suggestion_id,u.full_name,s.suggestion_type,s.suggested_name,s.created_at FROM skill_interest_suggestions s JOIN users u ON u.user_id=s.suggested_by WHERE s.status='PENDING' ORDER BY s.created_at";
        try(Connection c=DBConnection.getConnection();Statement st=c.createStatement();ResultSet r=st.executeQuery(q)){while(r.next())out.add(new String[]{r.getString(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5)});}return out;
    }
    public void reviewSuggestion(long suggestionId,long adminId,boolean approve)throws SQLException{
        try(Connection c=DBConnection.getConnection()){
            c.setAutoCommit(false);
            String q="SELECT suggestion_type,suggested_name,status FROM skill_interest_suggestions WHERE suggestion_id=? FOR UPDATE";
            String type,name,status;
            try(PreparedStatement p=c.prepareStatement(q)){p.setLong(1,suggestionId);try(ResultSet r=p.executeQuery()){if(!r.next())throw new SQLException("Suggestion not found");type=r.getString(1);name=r.getString(2);status=r.getString(3);}}
            if(!"PENDING".equals(status))throw new SQLException("Suggestion was already reviewed");
            if(approve){String table="SKILL".equals(type)?"skills":"interests",col="SKILL".equals(type)?"skill_name":"interest_name";try(PreparedStatement p=c.prepareStatement("INSERT IGNORE INTO "+table+"("+col+") VALUES(?)")){p.setString(1,name);p.executeUpdate();}}
            try(PreparedStatement p=c.prepareStatement("UPDATE skill_interest_suggestions SET status=?,reviewed_by=?,reviewed_at=NOW() WHERE suggestion_id=?")){p.setString(1,approve?"APPROVED":"REJECTED");p.setLong(2,adminId);p.setLong(3,suggestionId);p.executeUpdate();}
            c.commit();
        }
    }

    public List<String[]> masterList(String kind)throws SQLException{
        String table,col,id;
        switch(kind){case "Skills":table="skills";col="skill_name";id="skill_id";break;case "Interests":table="interests";col="interest_name";id="interest_id";break;case "Career Categories":table="career_categories";col="category_name";id="category_id";break;case "Assessment Categories":table="assessment_categories";col="category_name";id="assessment_category_id";break;default:throw new IllegalArgumentException("Unsupported catalogue");}
        List<String[]> out=new ArrayList<>();String q="SELECT "+id+","+col+",is_active FROM "+table+" ORDER BY "+id+" ASC";
        try(Connection c=DBConnection.getConnection();Statement st=c.createStatement();ResultSet r=st.executeQuery(q)){while(r.next())out.add(new String[]{r.getString(1),r.getString(2),r.getBoolean(3)?"ACTIVE":"INACTIVE"});}return out;
    }
    public void saveMaster(String kind,Long id,String name)throws SQLException{
        String table,col;switch(kind){case "Skills":table="skills";col="skill_name";break;case "Interests":table="interests";col="interest_name";break;case "Career Categories":case "Assessment Categories":table=kind.equals("Career Categories")?"career_categories":"assessment_categories";col="category_name";break;default:throw new IllegalArgumentException("Unsupported catalogue");}
        if(name==null||name.trim().isEmpty())throw new SQLException("Name is required");
        String q=id==null?"INSERT INTO "+table+"("+col+") VALUES(?)":"UPDATE "+table+" SET "+col+"=? WHERE "+(table.equals("skills")?"skill_id":table.equals("interests")?"interest_id":table.equals("career_categories")?"category_id":"assessment_category_id")+"=?";
        try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(q)){p.setString(1,name.trim());if(id!=null)p.setLong(2,id);p.executeUpdate();}
    }
    public void setMasterActive(String kind,long id,boolean active)throws SQLException{
        String table,key;switch(kind){case "Skills":table="skills";key="skill_id";break;case "Interests":table="interests";key="interest_id";break;case "Career Categories":table="career_categories";key="category_id";break;case "Assessment Categories":table="assessment_categories";key="assessment_category_id";break;default:throw new IllegalArgumentException("Unsupported catalogue");}
        try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("UPDATE "+table+" SET is_active=? WHERE "+key+"=?")){p.setBoolean(1,active);p.setLong(2,id);p.executeUpdate();}
    }
    public List<String[]> analyticsSummary()throws SQLException{
        List<String[]> out=new ArrayList<>();String[][] queries={{"Active students","SELECT COUNT(*) FROM users WHERE role='STUDENT' AND account_status='ACTIVE'"},{"Inactive students","SELECT COUNT(*) FROM users WHERE role='STUDENT' AND account_status='INACTIVE'"},{"Assessment attempts","SELECT COUNT(*) FROM assessment_attempts"},{"Recommendation sessions","SELECT COUNT(*) FROM recommendation_sessions"},{"Completed roadmap tasks","SELECT COUNT(*) FROM student_task_progress WHERE status='COMPLETED'"},{"Pending suggestions","SELECT COUNT(*) FROM skill_interest_suggestions WHERE status='PENDING'"}};
        try(Connection c=DBConnection.getConnection();Statement st=c.createStatement()){for(String[] q:queries)try(ResultSet r=st.executeQuery(q[1])){r.next();out.add(new String[]{q[0],String.valueOf(r.getInt(1))});}}return out;
    }
    public List<String[]> analyticsMonthlyAttempts()throws SQLException{
        List<String[]> out=new ArrayList<>();String q="SELECT DATE_FORMAT(started_at,'%Y-%m') month_label,COUNT(*) total FROM assessment_attempts WHERE started_at>=DATE_SUB(CURDATE(),INTERVAL 6 MONTH) GROUP BY DATE_FORMAT(started_at,'%Y-%m') ORDER BY month_label";
        try(Connection c=DBConnection.getConnection();Statement st=c.createStatement();ResultSet r=st.executeQuery(q)){while(r.next())out.add(new String[]{r.getString(1),r.getString(2)});}return out;
    }

    public List<String[]> careersAdmin()throws SQLException{List<String[]> out=new ArrayList<>();String q="SELECT career_id,career_name,COALESCE(description,''),is_active FROM careers ORDER BY career_name";try(Connection c=DBConnection.getConnection();Statement s=c.createStatement();ResultSet r=s.executeQuery(q)){while(r.next())out.add(new String[]{r.getString(1),r.getString(2),r.getString(3),r.getBoolean(4)?"ACTIVE":"INACTIVE"});}return out;}
    public void saveCareer(Long id,String name,String description)throws SQLException{if(name==null||name.trim().isEmpty()||description==null||description.trim().isEmpty())throw new SQLException("Career name and description are required");String q=id==null?"INSERT INTO careers(career_name,description) VALUES(?,?)":"UPDATE careers SET career_name=?,description=? WHERE career_id=?";try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(q)){p.setString(1,name.trim());p.setString(2,description.trim());if(id!=null)p.setLong(3,id);p.executeUpdate();}}
    public void setCareerActive(long id,boolean active)throws SQLException{try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("UPDATE careers SET is_active=? WHERE career_id=?")){p.setBoolean(1,active);p.setLong(2,id);p.executeUpdate();}}

}
