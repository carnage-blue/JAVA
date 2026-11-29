package com.pathfinder.dao;
import com.pathfinder.database.DBConnection;import java.sql.*;import java.util.*;
public class ResourceDAO {
 public List<String[]> list(String search,String difficulty,String access)throws SQLException{List<String[]> rows=new ArrayList<>();String sql="SELECT lr.resource_id,lr.title,lr.resource_type,lr.difficulty,lr.access_type,lr.resource_url,COALESCE(lr.description,'') FROM learning_resources lr WHERE lr.is_active=1 AND (?='' OR lr.title LIKE CONCAT('%',?,'%') OR lr.description LIKE CONCAT('%',?,'%')) AND (?='ALL' OR lr.difficulty=?) AND (?='ALL' OR lr.access_type=?) ORDER BY lr.created_at DESC";try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(sql)){p.setString(1,search);p.setString(2,search);p.setString(3,search);p.setString(4,difficulty);p.setString(5,difficulty);p.setString(6,access);p.setString(7,access);try(ResultSet r=p.executeQuery()){while(r.next())rows.add(new String[]{r.getString(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5),r.getString(6),r.getString(7)});}}return rows;}
 public List<String[]> listAdmin()throws SQLException{List<String[]> rows=new ArrayList<>();String q="SELECT resource_id,title,resource_type,difficulty,access_type,resource_url,COALESCE(description,''),is_active FROM learning_resources ORDER BY created_at DESC";try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(q);ResultSet r=p.executeQuery()){while(r.next())rows.add(new String[]{r.getString(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5),r.getString(6),r.getString(7),r.getBoolean(8)?"ACTIVE":"INACTIVE"});}return rows;}
 public void add(String title,String description,String url,String type,String difficulty,String access)throws SQLException{if(title.isBlank()||url.isBlank())throw new SQLException("Title and URL are required.");if(!url.matches("https?://.+"))throw new SQLException("URL must start with http:// or https://");String q="INSERT INTO learning_resources(title,description,resource_url,resource_type,difficulty,access_type) VALUES(?,?,?,?,?,?)";try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(q)){p.setString(1,title.trim());p.setString(2,description);p.setString(3,url.trim());p.setString(4,type);p.setString(5,difficulty);p.setString(6,access);p.executeUpdate();}}
 public void setActive(long id,boolean active)throws SQLException{try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("UPDATE learning_resources SET is_active=? WHERE resource_id=?")){p.setBoolean(1,active);p.setLong(2,id);p.executeUpdate();}}
 public List<String[]> listSkills() throws SQLException { List<String[]> rows=new ArrayList<>(); try(Connection c=DBConnection.getConnection(); PreparedStatement p=c.prepareStatement("SELECT skill_id,skill_name FROM skills WHERE is_active=1 ORDER BY skill_name"); ResultSet r=p.executeQuery()){while(r.next())rows.add(new String[]{r.getString(1),r.getString(2)});} return rows; }
 public Set<Long> mappedSkillIds(long resourceId) throws SQLException { Set<Long> ids=new LinkedHashSet<>(); try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("SELECT skill_id FROM resource_skills WHERE resource_id=?")){p.setLong(1,resourceId);try(ResultSet r=p.executeQuery()){while(r.next())ids.add(r.getLong(1));}}return ids; }
 public void replaceSkillMappings(long resourceId,Collection<Long> skillIds) throws SQLException {
  try(Connection c=DBConnection.getConnection()) {
   c.setAutoCommit(false);
   try {
    try(PreparedStatement check=c.prepareStatement("SELECT resource_id FROM learning_resources WHERE resource_id=? FOR UPDATE")){check.setLong(1,resourceId);try(ResultSet r=check.executeQuery()){if(!r.next())throw new SQLException("Resource no longer exists.");}}
    try(PreparedStatement d=c.prepareStatement("DELETE FROM resource_skills WHERE resource_id=?")){d.setLong(1,resourceId);d.executeUpdate();}
    try(PreparedStatement i=c.prepareStatement("INSERT INTO resource_skills(resource_id,skill_id) VALUES(?,?)")){for(Long id:new LinkedHashSet<>(skillIds)){i.setLong(1,resourceId);i.setLong(2,id);i.addBatch();}i.executeBatch();}
    c.commit();
   } catch(Exception e) { c.rollback(); if(e instanceof SQLException se)throw se; throw new SQLException(e); }
   finally { c.setAutoCommit(true); }
  }
 }

}
