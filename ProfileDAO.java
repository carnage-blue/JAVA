package com.pathfinder.dao;
import com.pathfinder.database.DBConnection;
import java.sql.*;
import java.util.*;
public class ProfileDAO {
    public void saveBasicProfile(long uid,String education,String department,String institution,String semester,String goal,String bio,Long targetCareerCategory,List<String> skills,List<String> interests,Map<String,String> levels)throws SQLException{
        try(Connection c=DBConnection.getConnection()){
            c.setAutoCommit(false);
            try {
            try(PreparedStatement p=c.prepareStatement("INSERT INTO student_profiles(user_id,education_level,department,institution,current_semester,career_goal,short_bio,target_career_category_id) VALUES(?,?,?,?,?,?,?,?) ON DUPLICATE KEY UPDATE education_level=VALUES(education_level),department=VALUES(department),institution=VALUES(institution),current_semester=VALUES(current_semester),career_goal=VALUES(career_goal),short_bio=VALUES(short_bio),target_career_category_id=VALUES(target_career_category_id)")){
                p.setLong(1,uid);p.setString(2,education);p.setString(3,department);p.setString(4,institution);p.setString(5,semester);p.setString(6,goal);p.setString(7,bio);if(targetCareerCategory==null)p.setNull(8,Types.BIGINT);else p.setLong(8,targetCareerCategory);p.executeUpdate();
            }
            replaceSkills(c,uid,skills,levels); replaceInterests(c,uid,interests);
            try(PreparedStatement p=c.prepareStatement("INSERT INTO activity_logs(user_id,activity_type,description) VALUES(?,'PROFILE_UPDATED','Student profile updated')")){p.setLong(1,uid);p.executeUpdate();}
            c.commit();
            } catch(SQLException|RuntimeException e) {
                c.rollback();
                throw e;
            }
        }
    }
    private void replaceSkills(Connection c,long uid,List<String> skills,Map<String,String> levels)throws SQLException{
        List<Long> selectedIds=new ArrayList<>();
        for(String name:skills){
            long id=upsertMaster(c,"skills","skill_name",name);
            selectedIds.add(id);
            String level=levels.getOrDefault(name,"BEGINNER");
            // Preserve Admin-verified proficiency for an existing student-skill row.
            try(PreparedStatement p=c.prepareStatement(
                    "INSERT INTO student_skills(user_id,skill_id,self_assessed_level) VALUES(?,?,?) "
                    + "ON DUPLICATE KEY UPDATE self_assessed_level=VALUES(self_assessed_level)")){
                p.setLong(1,uid);p.setLong(2,id);p.setString(3,level);p.executeUpdate();
            }
        }
        if(selectedIds.isEmpty()){
            try(PreparedStatement d=c.prepareStatement("DELETE FROM student_skills WHERE user_id=?")){
                d.setLong(1,uid);d.executeUpdate();
            }
        }else{
            String placeholders=String.join(",",Collections.nCopies(selectedIds.size(),"?"));
            try(PreparedStatement d=c.prepareStatement("DELETE FROM student_skills WHERE user_id=? AND skill_id NOT IN ("+placeholders+")")){
                d.setLong(1,uid);int index=2;for(Long id:selectedIds)d.setLong(index++,id);d.executeUpdate();
            }
        }
    }
    private void replaceInterests(Connection c,long uid,List<String> interests)throws SQLException{
        try(PreparedStatement d=c.prepareStatement("DELETE FROM student_interests WHERE user_id=?")){d.setLong(1,uid);d.executeUpdate();}
        for(String name:interests){long id=upsertMaster(c,"interests","interest_name",name);try(PreparedStatement p=c.prepareStatement("INSERT INTO student_interests(user_id,interest_id) VALUES(?,?)")){p.setLong(1,uid);p.setLong(2,id);p.executeUpdate();}}
    }
    private long upsertMaster(Connection c,String table,String col,String name)throws SQLException{
        if(!table.equals("skills")&&!table.equals("interests"))throw new IllegalArgumentException("Invalid master table");
        try(PreparedStatement p=c.prepareStatement("INSERT IGNORE INTO "+table+"("+col+") VALUES(?)")){p.setString(1,name.trim());p.executeUpdate();}
        try(PreparedStatement p=c.prepareStatement("SELECT "+(table.equals("skills")?"skill_id":"interest_id")+" FROM "+table+" WHERE "+col+"=?")){p.setString(1,name.trim());try(ResultSet r=p.executeQuery()){if(r.next())return r.getLong(1);}}
        throw new SQLException("Could not resolve "+name);
    }
    public List<String> masterNames(String table)throws SQLException{
        if(!table.equals("skills")&&!table.equals("interests"))throw new IllegalArgumentException("Invalid table");
        List<String> out=new ArrayList<>();try(Connection c=DBConnection.getConnection();Statement s=c.createStatement();ResultSet r=s.executeQuery("SELECT "+(table.equals("skills")?"skill_name":"interest_name")+" FROM "+table+" WHERE is_active=1 ORDER BY 1")){while(r.next())out.add(r.getString(1));}return out;
    }
    public List<String[]> careerCategories()throws SQLException{List<String[]> out=new ArrayList<>();String q="SELECT category_id,category_name FROM career_categories WHERE is_active=1 ORDER BY category_name";try(Connection c=DBConnection.getConnection();Statement st=c.createStatement();ResultSet r=st.executeQuery(q)){while(r.next())out.add(new String[]{r.getString(1),r.getString(2)});}return out;}
    public Set<String> selectedNames(long uid,String kind)throws SQLException{
        boolean skill="skills".equals(kind); if(!skill&&!"interests".equals(kind))throw new IllegalArgumentException("Invalid selection type");
        String q=skill?"SELECT s.skill_name FROM student_skills x JOIN skills s ON s.skill_id=x.skill_id WHERE x.user_id=?":"SELECT i.interest_name FROM student_interests x JOIN interests i ON i.interest_id=x.interest_id WHERE x.user_id=?";
        Set<String> out=new HashSet<>();try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(q)){p.setLong(1,uid);try(ResultSet r=p.executeQuery()){while(r.next())out.add(r.getString(1));}}return out;
    }
    public Map<String,String> loadProfile(long uid)throws SQLException{
        Map<String,String> m=new HashMap<>();String q="SELECT education_level,department,institution,current_semester,career_goal,short_bio,target_career_category_id FROM student_profiles WHERE user_id=?";
        try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(q)){p.setLong(1,uid);try(ResultSet r=p.executeQuery()){if(r.next())for(String k:List.of("education_level","department","institution","current_semester","career_goal","short_bio","target_career_category_id"))m.put(k,Objects.toString(r.getString(k),""));}}return m;
    }
}
