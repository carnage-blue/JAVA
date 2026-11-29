package com.pathfinder.dao;

import com.pathfinder.database.DBConnection;
import java.sql.*;
import java.util.*;

public class RoadmapDAO {

    public List<String[]> activeCareers() throws SQLException { List<String[]> a=new ArrayList<>();try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("SELECT career_id,career_name FROM careers WHERE is_active=1 ORDER BY career_name");ResultSet r=p.executeQuery()){while(r.next())a.add(new String[]{r.getString(1),r.getString(2)});}return a; }
    public void createStarterTemplate(long careerId,String templateName,String[] phaseTitles,String[] taskTitles) throws SQLException {
        try(Connection c=DBConnection.getConnection()){c.setAutoCommit(false);try{
            long template;try(PreparedStatement p=c.prepareStatement("INSERT INTO roadmap_templates(career_id,template_name,description) VALUES(?,?,?)",Statement.RETURN_GENERATED_KEYS)){p.setLong(1,careerId);p.setString(2,templateName);p.setString(3,"Admin-created phased learning roadmap");p.executeUpdate();try(ResultSet r=p.getGeneratedKeys()){r.next();template=r.getLong(1);}}
            String[] levels={"BEGINNER","INTERMEDIATE","ADVANCED"};for(int i=0;i<3;i++){long phase;try(PreparedStatement p=c.prepareStatement("INSERT INTO roadmap_phases(roadmap_template_id,phase_level,phase_title,description,display_order) VALUES(?,?,?,?,?)",Statement.RETURN_GENERATED_KEYS)){p.setLong(1,template);p.setString(2,levels[i]);p.setString(3,phaseTitles[i]);p.setString(4,"Complete the tasks in this phase before moving forward.");p.setInt(5,i+1);p.executeUpdate();try(ResultSet r=p.getGeneratedKeys()){r.next();phase=r.getLong(1);}}try(PreparedStatement p=c.prepareStatement("INSERT INTO roadmap_tasks(phase_id,task_title,task_description,display_order) VALUES(?,?,?,1)")){p.setLong(1,phase);p.setString(2,taskTitles[i]);p.setString(3,"Complete this learning task and mark it complete in your roadmap.");p.executeUpdate();}}
            c.commit();}catch(Exception e){c.rollback();if(e instanceof SQLException se)throw se;throw new SQLException(e);}finally{c.setAutoCommit(true);}}
    }

    public List<String[]> templatesForCareer(long careerId) throws SQLException { List<String[]> rows=new ArrayList<>(); String q="SELECT roadmap_template_id,template_name FROM roadmap_templates WHERE career_id=? AND is_active=1 ORDER BY template_name"; try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(q)){p.setLong(1,careerId);try(ResultSet r=p.executeQuery()){while(r.next())rows.add(new String[]{r.getString(1),r.getString(2)});}}return rows; }
    public List<String[]> phasesForTemplate(long templateId) throws SQLException { List<String[]> rows=new ArrayList<>();String q="SELECT phase_id,phase_level,phase_title FROM roadmap_phases WHERE roadmap_template_id=? ORDER BY display_order";try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(q)){p.setLong(1,templateId);try(ResultSet r=p.executeQuery()){while(r.next())rows.add(new String[]{r.getString(1),r.getString(2),r.getString(3)});}}return rows; }
    public List<String[]> tasksForPhase(long phaseId) throws SQLException { List<String[]> rows=new ArrayList<>();String q="SELECT task_id,task_title,COALESCE(task_description,''),COALESCE(CAST(estimated_hours AS CHAR),''),is_active FROM roadmap_tasks WHERE phase_id=? ORDER BY display_order";try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(q)){p.setLong(1,phaseId);try(ResultSet r=p.executeQuery()){while(r.next())rows.add(new String[]{r.getString(1),r.getString(2),r.getString(3),r.getString(4),r.getBoolean(5)?"ACTIVE":"INACTIVE"});}}return rows; }
    public void addTask(long phaseId,String title,String description,Double hours,Long skillId,Long resourceId) throws SQLException { if(title==null||title.isBlank())throw new SQLException("Task title is required.");String q="INSERT INTO roadmap_tasks(phase_id,skill_id,resource_id,task_title,task_description,estimated_hours,display_order) SELECT ?,?,?,?,?,?,COALESCE(MAX(display_order),0)+1 FROM roadmap_tasks WHERE phase_id=?";try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(q)){p.setLong(1,phaseId);if(skillId==null)p.setNull(2,Types.BIGINT);else p.setLong(2,skillId);if(resourceId==null)p.setNull(3,Types.BIGINT);else p.setLong(3,resourceId);p.setString(4,title.trim());p.setString(5,description);if(hours==null)p.setNull(6,Types.DECIMAL);else p.setDouble(6,hours);p.setLong(7,phaseId);p.executeUpdate();} }
    public void setTaskActive(long taskId,boolean active) throws SQLException {try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("UPDATE roadmap_tasks SET is_active=? WHERE task_id=?")){p.setBoolean(1,active);p.setLong(2,taskId);if(p.executeUpdate()!=1)throw new SQLException("Task not found.");}}

    public List<String[]> recommendedCareers(long userId) throws SQLException {
        String sql = "SELECT rr.career_id,rr.career_name_snapshot,rr.recommendation_result_id FROM recommendation_results rr JOIN recommendation_sessions rs ON rs.recommendation_session_id=rr.recommendation_session_id WHERE rs.user_id=? AND rs.recommendation_session_id=(SELECT MAX(recommendation_session_id) FROM recommendation_sessions WHERE user_id=?) ORDER BY rr.rank_position";
        List<String[]> rows=new ArrayList<>();
        try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(sql)){p.setLong(1,userId);p.setLong(2,userId);try(ResultSet r=p.executeQuery()){while(r.next())rows.add(new String[]{r.getString(1),r.getString(2),r.getString(3)});}}
        return rows;
    }

    public void generate(long userId,long careerId,long resultId) throws SQLException {
        try(Connection c=DBConnection.getConnection()){
            c.setAutoCommit(false);
            try {
                long templateId;
                try(PreparedStatement p=c.prepareStatement("SELECT roadmap_template_id FROM roadmap_templates WHERE career_id=? AND is_active=1 ORDER BY roadmap_template_id LIMIT 1")){
                    p.setLong(1,careerId);try(ResultSet r=p.executeQuery()){if(!r.next())throw new SQLException("No active roadmap template exists for this career. Admin must create one first.");templateId=r.getLong(1);}
                }
                long roadmapId;
                try(PreparedStatement p=c.prepareStatement("SELECT student_roadmap_id FROM student_roadmaps WHERE user_id=? AND career_id=?")){p.setLong(1,userId);p.setLong(2,careerId);try(ResultSet r=p.executeQuery()){if(r.next()){roadmapId=r.getLong(1);try(PreparedStatement u=c.prepareStatement("UPDATE student_roadmaps SET roadmap_template_id=?,recommendation_result_id=?,is_active=1,generated_at=CURRENT_TIMESTAMP WHERE student_roadmap_id=?")){u.setLong(1,templateId);u.setLong(2,resultId);u.setLong(3,roadmapId);u.executeUpdate();}}else{try(PreparedStatement i=c.prepareStatement("INSERT INTO student_roadmaps(user_id,career_id,roadmap_template_id,recommendation_result_id) VALUES(?,?,?,?)",Statement.RETURN_GENERATED_KEYS)){i.setLong(1,userId);i.setLong(2,careerId);i.setLong(3,templateId);i.setLong(4,resultId);i.executeUpdate();try(ResultSet k=i.getGeneratedKeys()){k.next();roadmapId=k.getLong(1);}}}}}
                try(PreparedStatement p=c.prepareStatement("INSERT IGNORE INTO student_task_progress(student_roadmap_id,task_id) SELECT ?,t.task_id FROM roadmap_tasks t JOIN roadmap_phases ph ON ph.phase_id=t.phase_id WHERE ph.roadmap_template_id=? AND t.is_active=1")){p.setLong(1,roadmapId);p.setLong(2,templateId);p.executeUpdate();}
                c.commit();
            } catch(Exception e){c.rollback();if(e instanceof SQLException se)throw se;throw new SQLException(e);} finally{c.setAutoCommit(true);}
        }
    }

    public List<String[]> tasks(long userId,long careerId) throws SQLException {
        String sql="SELECT sr.student_roadmap_id,t.task_id,ph.phase_level,ph.phase_title,t.task_title,COALESCE(t.task_description,''),COALESCE(CAST(t.estimated_hours AS CHAR),''),COALESCE(pr.status,'NOT_STARTED'),COALESCE(lr.title,'') FROM student_roadmaps sr JOIN roadmap_phases ph ON ph.roadmap_template_id=sr.roadmap_template_id JOIN roadmap_tasks t ON t.phase_id=ph.phase_id LEFT JOIN student_task_progress pr ON pr.student_roadmap_id=sr.student_roadmap_id AND pr.task_id=t.task_id LEFT JOIN learning_resources lr ON lr.resource_id=t.resource_id WHERE sr.user_id=? AND sr.career_id=? AND sr.is_active=1 AND t.is_active=1 ORDER BY ph.display_order,t.display_order";
        List<String[]> rows=new ArrayList<>();try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(sql)){p.setLong(1,userId);p.setLong(2,careerId);try(ResultSet r=p.executeQuery()){while(r.next())rows.add(new String[]{r.getString(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5),r.getString(6),r.getString(7),r.getString(8),r.getString(9)});}}return rows;
    }

    public void setCompleted(long userId,long roadmapId,long taskId,boolean completed) throws SQLException {
        String sql="UPDATE student_task_progress pr JOIN student_roadmaps sr ON sr.student_roadmap_id=pr.student_roadmap_id SET pr.status=?,pr.completed_at=? WHERE pr.student_roadmap_id=? AND pr.task_id=? AND sr.user_id=? AND sr.is_active=1";
        try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(sql)){p.setString(1,completed?"COMPLETED":"NOT_STARTED");if(completed)p.setTimestamp(2,new Timestamp(System.currentTimeMillis()));else p.setNull(2,Types.TIMESTAMP);p.setLong(3,roadmapId);p.setLong(4,taskId);p.setLong(5,userId);if(p.executeUpdate()!=1)throw new SQLException("Progress record not found or this roadmap does not belong to the current student.");}
    }

    public String progressSummary(long userId,long careerId) throws SQLException {
        String sql="SELECT COUNT(*),SUM(CASE WHEN pr.status='COMPLETED' THEN 1 ELSE 0 END) FROM student_roadmaps sr JOIN roadmap_phases ph ON ph.roadmap_template_id=sr.roadmap_template_id JOIN roadmap_tasks t ON t.phase_id=ph.phase_id LEFT JOIN student_task_progress pr ON pr.student_roadmap_id=sr.student_roadmap_id AND pr.task_id=t.task_id WHERE sr.user_id=? AND sr.career_id=? AND sr.is_active=1 AND t.is_active=1";
        try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(sql)){p.setLong(1,userId);p.setLong(2,careerId);try(ResultSet r=p.executeQuery()){if(r.next()){int total=r.getInt(1),done=r.getInt(2);return total==0?"No tasks in this roadmap.":String.format("Progress: %d/%d tasks completed (%.1f%%)",done,total,done*100.0/total);}}}return "No roadmap found.";
    }
}
