package com.pathfinder.dao;

import com.pathfinder.database.DBConnection;
import java.sql.*;
import java.util.*;

/** Student-facing career catalogue, details, shortlist and two-career comparison. */
public class CareerDAO {
    public List<String[]> activeCareers() throws SQLException {
        List<String[]> rows = new ArrayList<>();
        String q = "SELECT career_id,career_name,COALESCE(description,'') FROM careers WHERE is_active=1 ORDER BY career_name";
        try (Connection c=DBConnection.getConnection(); PreparedStatement p=c.prepareStatement(q); ResultSet r=p.executeQuery()) {
            while(r.next()) rows.add(new String[]{r.getString(1),r.getString(2),r.getString(3)});
        }
        return rows;
    }

    /** fields: id,name,description,responsibilities,education,salary,outlook,growth,skills */
    public String[] details(long careerId) throws SQLException {
        String q="SELECT c.career_id,c.career_name,COALESCE(c.description,''),COALESCE(c.responsibilities,''),COALESCE(c.education_requirements,''),"+
                "CASE WHEN c.salary_min IS NULL AND c.salary_max IS NULL THEN 'Not specified' ELSE CONCAT(COALESCE(c.salary_currency,'BDT'),' ',COALESCE(FORMAT(c.salary_min,0),'?'),' - ',COALESCE(FORMAT(c.salary_max,0),'?')) END,"+
                "COALESCE(c.job_outlook,''),COALESCE(c.growth_opportunities,''),"+
                "COALESCE((SELECT GROUP_CONCAT(CONCAT(s.skill_name,' (',cs.required_level,')') ORDER BY s.skill_name SEPARATOR ', ') FROM career_skills cs JOIN skills s ON s.skill_id=cs.skill_id WHERE cs.career_id=c.career_id),'Not specified') " +
                "FROM careers c WHERE c.career_id=? AND c.is_active=1";
        try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(q)){p.setLong(1,careerId);try(ResultSet r=p.executeQuery()){if(!r.next())throw new SQLException("Career not found or inactive.");String[] a=new String[9];for(int i=0;i<9;i++)a[i]=r.getString(i+1);return a;}}
    }

    public List<String[]> adminCareers() throws SQLException {
        List<String[]> out=new ArrayList<>();
        String q="SELECT c.career_id,c.career_name,COALESCE(cc.category_name,'Uncategorized'),COALESCE(c.salary_currency,'BDT'),COALESCE(c.salary_min,''),COALESCE(c.salary_max,''),c.is_active FROM careers c LEFT JOIN career_categories cc ON cc.category_id=c.category_id ORDER BY c.career_name";
        try(Connection c=DBConnection.getConnection();Statement st=c.createStatement();ResultSet r=st.executeQuery(q)){while(r.next())out.add(new String[]{r.getString(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5),r.getString(6),r.getBoolean(7)?"ACTIVE":"INACTIVE"});}return out;
    }
    public List<String[]> categories() throws SQLException { return master("SELECT category_id,category_name FROM career_categories WHERE is_active=1 ORDER BY category_name"); }
    public List<String[]> master(String sql) throws SQLException { List<String[]> a=new ArrayList<>();try(Connection c=DBConnection.getConnection();Statement st=c.createStatement();ResultSet r=st.executeQuery(sql)){while(r.next())a.add(new String[]{r.getString(1),r.getString(2)});}return a; }
    public void saveCareerFull(Long id,Long categoryId,String name,String description,String responsibilities,String education,String minSalary,String maxSalary,String currency,String outlook,String growth,String minimumEducation) throws SQLException {
        if(name==null||name.isBlank()||description==null||description.isBlank())throw new SQLException("Career name and description are required.");
        java.math.BigDecimal min=parseMoney(minSalary),max=parseMoney(maxSalary);if(min!=null&&max!=null&&max.compareTo(min)<0)throw new SQLException("Maximum salary cannot be lower than minimum salary.");
        String q=id==null?"INSERT INTO careers(category_id,career_name,description,responsibilities,education_requirements,minimum_education_level,salary_min,salary_max,salary_currency,job_outlook,growth_opportunities) VALUES(?,?,?,?,?,?,?,?,?,?,?)":"UPDATE careers SET category_id=?,career_name=?,description=?,responsibilities=?,education_requirements=?,minimum_education_level=?,salary_min=?,salary_max=?,salary_currency=?,job_outlook=?,growth_opportunities=? WHERE career_id=?";
        try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(q)){if(categoryId==null)p.setNull(1,Types.BIGINT);else p.setLong(1,categoryId);p.setString(2,name.trim());p.setString(3,description.trim());p.setString(4,blankNull(responsibilities));p.setString(5,blankNull(education));p.setString(6,minimumEducation==null?"ANY":minimumEducation);if(min==null)p.setNull(7,Types.DECIMAL);else p.setBigDecimal(7,min);if(max==null)p.setNull(8,Types.DECIMAL);else p.setBigDecimal(8,max);p.setString(9,(currency==null||currency.isBlank()?"BDT":currency.trim().toUpperCase(Locale.ROOT)));p.setString(10,blankNull(outlook));p.setString(11,blankNull(growth));if(id!=null)p.setLong(12,id);p.executeUpdate();}
    }
    private static String blankNull(String s){return s==null||s.isBlank()?null:s.trim();}
    private static java.math.BigDecimal parseMoney(String s)throws SQLException{if(s==null||s.isBlank())return null;try{return new java.math.BigDecimal(s.trim());}catch(NumberFormatException e){throw new SQLException("Salary must be a valid number.");}}
    public String[] careerFull(long id)throws SQLException{String q="SELECT category_id,career_name,description,COALESCE(responsibilities,''),COALESCE(education_requirements,''),COALESCE(minimum_education_level,'ANY'),COALESCE(salary_min,''),COALESCE(salary_max,''),salary_currency,COALESCE(job_outlook,''),COALESCE(growth_opportunities,'') FROM careers WHERE career_id=?";try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(q)){p.setLong(1,id);try(ResultSet r=p.executeQuery()){if(!r.next())throw new SQLException("Career not found.");String[] a=new String[11];for(int i=0;i<11;i++)a[i]=r.getString(i+1);return a;}}}
    public List<String[]> mappings(long careerId,boolean skills)throws SQLException{String q=skills?"SELECT s.skill_id,s.skill_name,cs.required_level,cs.importance_weight FROM career_skills cs JOIN skills s ON s.skill_id=cs.skill_id WHERE cs.career_id=? ORDER BY s.skill_name":"SELECT i.interest_id,i.interest_name,'-' AS required_level,ci.importance_weight FROM career_interests ci JOIN interests i ON i.interest_id=ci.interest_id WHERE ci.career_id=? ORDER BY i.interest_name";List<String[]> a=new ArrayList<>();try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(q)){p.setLong(1,careerId);try(ResultSet r=p.executeQuery()){while(r.next())a.add(new String[]{r.getString(1),r.getString(2),r.getString(3),r.getString(4)});}}return a;}
    public List<String[]> availableMasters(boolean skills)throws SQLException{return master(skills?"SELECT skill_id,skill_name FROM skills WHERE is_active=1 ORDER BY skill_name":"SELECT interest_id,interest_name FROM interests WHERE is_active=1 ORDER BY interest_name");}
    public void addMapping(long careerId,long masterId,boolean skills,String level,double weight)throws SQLException{if(!Double.isFinite(weight)||weight<=0)throw new SQLException("Importance weight must be greater than zero.");String q=skills?"INSERT INTO career_skills(career_id,skill_id,required_level,importance_weight) VALUES(?,?,?,?) ON DUPLICATE KEY UPDATE required_level=VALUES(required_level),importance_weight=VALUES(importance_weight)":"INSERT INTO career_interests(career_id,interest_id,importance_weight) VALUES(?,?,?) ON DUPLICATE KEY UPDATE importance_weight=VALUES(importance_weight)";try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(q)){p.setLong(1,careerId);p.setLong(2,masterId);if(skills){p.setString(3,level);p.setDouble(4,weight);}else p.setDouble(3,weight);p.executeUpdate();}}
    public void removeMapping(long careerId,long masterId,boolean skills)throws SQLException{String q=skills?"DELETE FROM career_skills WHERE career_id=? AND skill_id=?":"DELETE FROM career_interests WHERE career_id=? AND interest_id=?";try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(q)){p.setLong(1,careerId);p.setLong(2,masterId);p.executeUpdate();}}

    public List<String[]> goalKeywords(long careerId)throws SQLException{List<String[]> a=new ArrayList<>();try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("SELECT goal_keyword FROM career_goal_keywords WHERE career_id=? ORDER BY goal_keyword")){p.setLong(1,careerId);try(ResultSet x=p.executeQuery()){while(x.next())a.add(new String[]{x.getString(1)});}}return a;}
    public void addGoalKeyword(long careerId,String keyword)throws SQLException{if(keyword==null||keyword.trim().length()<3)throw new SQLException("Enter a goal keyword with at least 3 characters.");try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("INSERT IGNORE INTO career_goal_keywords(career_id,goal_keyword) VALUES(?,?)")){p.setLong(1,careerId);p.setString(2,keyword.trim().toLowerCase(Locale.ROOT));p.executeUpdate();}}
    public void removeGoalKeyword(long careerId,String keyword)throws SQLException{try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("DELETE FROM career_goal_keywords WHERE career_id=? AND goal_keyword=?")){p.setLong(1,careerId);p.setString(2,keyword);p.executeUpdate();}}

    public void setCareerActive(long careerId,boolean active) throws SQLException { try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("UPDATE careers SET is_active=? WHERE career_id=?")){p.setBoolean(1,active);p.setLong(2,careerId);if(p.executeUpdate()==0)throw new SQLException("Career not found.");} }

    public void save(long userId,long careerId) throws SQLException {
        String q="INSERT IGNORE INTO saved_careers(user_id,career_id) SELECT ?,career_id FROM careers WHERE career_id=? AND is_active=1";
        try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(q)){p.setLong(1,userId);p.setLong(2,careerId);if(p.executeUpdate()==0)throw new SQLException("Career is unavailable or already saved.");}
    }
    public void remove(long userId,long careerId) throws SQLException {
        try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("DELETE FROM saved_careers WHERE user_id=? AND career_id=?")){p.setLong(1,userId);p.setLong(2,careerId);p.executeUpdate();}
    }
    public List<String[]> shortlist(long userId) throws SQLException {
        List<String[]> rows=new ArrayList<>();String q="SELECT c.career_id,c.career_name,COALESCE(c.description,'') FROM saved_careers s JOIN careers c ON c.career_id=s.career_id WHERE s.user_id=? AND c.is_active=1 ORDER BY s.saved_at DESC";
        try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(q)){p.setLong(1,userId);try(ResultSet r=p.executeQuery()){while(r.next())rows.add(new String[]{r.getString(1),r.getString(2),r.getString(3)});}}return rows;
    }
}
