package com.pathfinder.dao;

import com.pathfinder.database.DBConnection;
import com.pathfinder.model.*;
import org.mindrot.jbcrypt.BCrypt;
import com.pathfinder.utils.MailService;
import javax.mail.MessagingException;
import java.security.SecureRandom;
import java.sql.*;

public class AuthDAO {
    public boolean adminExists() throws SQLException {
        String q="SELECT COUNT(*) FROM users WHERE role='ADMIN'";
        try(Connection c=DBConnection.getConnection(); Statement s=c.createStatement(); ResultSet r=s.executeQuery(q)){r.next();return r.getInt(1)>0;}
    }
    public void createFirstAdmin(String name,String email,String password) throws SQLException {
        if(name==null||name.isBlank()||!validEmail(email)||password==null||password.length()<10)
            throw new IllegalArgumentException("Enter a name, valid email and password (minimum 10 characters).");
        try(Connection c=DBConnection.getConnection()){
            c.setAutoCommit(false);
            try(Statement s=c.createStatement();ResultSet r=s.executeQuery("SELECT COUNT(*) FROM users WHERE role='ADMIN'")){
                r.next(); if(r.getInt(1)>0) throw new SQLException("First admin has already been created.");
            }
            try(PreparedStatement p=c.prepareStatement("INSERT INTO users(full_name,email,password_hash,role) VALUES(?,?,?,'ADMIN')")){
                p.setString(1,name.trim());p.setString(2,email.trim().toLowerCase());p.setString(3,BCrypt.hashpw(password,BCrypt.gensalt(12)));p.executeUpdate();
            }
            c.commit();
        }
    }
    public void registerStudent(String name,String email,String password) throws SQLException {
        if(name==null||name.isBlank()||!validEmail(email)||password==null||password.length()<8)
            throw new IllegalArgumentException("Enter a name, valid email and password (minimum 8 characters).");
        String q="INSERT INTO users(full_name,email,password_hash,role) VALUES(?,?,?,'STUDENT')";
        try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(q)){
            p.setString(1,name.trim());p.setString(2,email.trim().toLowerCase());p.setString(3,BCrypt.hashpw(password,BCrypt.gensalt(12)));p.executeUpdate();
        }
        try { NotificationDAO.notifyAdmins("NEW_STUDENT","New student registration",name.trim()+" registered with email "+email.trim().toLowerCase()+"."); } catch (SQLException notificationError) { System.err.println("Could not create admin registration notification: "+notificationError.getMessage()); }
    }

    public void requestPasswordReset(String email) throws Exception {
        String normalized=email==null?"":email.trim().toLowerCase();
        long userId; String actualEmail;
        try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("SELECT user_id,email FROM users WHERE email=? AND role='STUDENT' AND account_status='ACTIVE'")){
            p.setString(1,normalized);try(ResultSet r=p.executeQuery()){if(!r.next())throw new IllegalArgumentException("No active student account found for that email.");userId=r.getLong(1);actualEmail=r.getString(2);}}
        try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("SELECT COUNT(*) FROM otp_tokens WHERE user_id=? AND purpose='PASSWORD_RESET' AND created_at>DATE_SUB(NOW(),INTERVAL 60 SECOND)")){
            p.setLong(1,userId);try(ResultSet r=p.executeQuery()){r.next();if(r.getInt(1)>0)throw new IllegalArgumentException("Please wait 60 seconds before requesting another OTP.");}}
        String otp=String.format(java.util.Locale.ROOT,"%06d",new SecureRandom().nextInt(1_000_000));
        try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("INSERT INTO otp_tokens(user_id,purpose,otp_hash,expires_at) VALUES(?,'PASSWORD_RESET',?,DATE_ADD(NOW(),INTERVAL 5 MINUTE))")){
            p.setLong(1,userId);p.setString(2,BCrypt.hashpw(otp,BCrypt.gensalt(10)));p.executeUpdate();}
        try{MailService.sendOtp(actualEmail,otp);}catch(MessagingException ex){throw new Exception("OTP could not be emailed. Check SMTP configuration. "+ex.getMessage(),ex);}
    }
    public void resetPassword(String email,String otp,String newPassword) throws Exception {
        if(newPassword==null||newPassword.length()<8)throw new IllegalArgumentException("New password must contain at least 8 characters.");
        String q="SELECT o.otp_id,o.user_id,o.otp_hash,o.failed_attempts FROM otp_tokens o JOIN users u ON u.user_id=o.user_id WHERE u.email=? AND o.purpose='PASSWORD_RESET' AND o.is_used=FALSE AND o.expires_at>NOW() ORDER BY o.created_at DESC LIMIT 1";
        long otpId,userId;String hash;int failed;
        try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(q)){p.setString(1,email.trim().toLowerCase());try(ResultSet r=p.executeQuery()){if(!r.next())throw new IllegalArgumentException("OTP is invalid or expired. Request a new one.");otpId=r.getLong(1);userId=r.getLong(2);hash=r.getString(3);failed=r.getInt(4);}}
        if(failed>=5)throw new IllegalArgumentException("OTP attempt limit reached. Request a new OTP.");
        if(otp==null||!BCrypt.checkpw(otp.trim(),hash)){try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("UPDATE otp_tokens SET failed_attempts=failed_attempts+1 WHERE otp_id=?")){p.setLong(1,otpId);p.executeUpdate();}throw new IllegalArgumentException("Incorrect OTP.");}
        try(Connection c=DBConnection.getConnection()){c.setAutoCommit(false);try(PreparedStatement u=c.prepareStatement("UPDATE users SET password_hash=? WHERE user_id=?");PreparedStatement t=c.prepareStatement("UPDATE otp_tokens SET is_used=TRUE WHERE otp_id=?")){u.setString(1,BCrypt.hashpw(newPassword,BCrypt.gensalt(12)));u.setLong(2,userId);u.executeUpdate();t.setLong(1,otpId);t.executeUpdate();c.commit();}catch(Exception e){c.rollback();throw e;}}
    }

    public User login(String email,String password) throws SQLException {
        String q="SELECT user_id,full_name,email,password_hash,role,account_status FROM users WHERE email=?";
        try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(q)){
            p.setString(1,email.trim().toLowerCase());
            long id; String name,mail,role;
            try(ResultSet r=p.executeQuery()){
                if(!r.next()||!"ACTIVE".equals(r.getString("account_status"))||!BCrypt.checkpw(password,r.getString("password_hash")))return null;
                id=r.getLong("user_id");name=r.getString("full_name");mail=r.getString("email");role=r.getString("role");
            }
            try(PreparedStatement u=c.prepareStatement("UPDATE users SET last_login_at=NOW() WHERE user_id=?")){u.setLong(1,id);u.executeUpdate();}
            log(c,id,"LOGIN","Successful login");
            return "ADMIN".equals(role)?new Admin(id,name,mail):new Student(id,name,mail);
        }
    }
    public void logLogout(long userId) throws SQLException {try(Connection c=DBConnection.getConnection()){log(c,userId,"LOGOUT","User logged out");}}
    private void log(Connection c,long uid,String type,String description)throws SQLException{
        try(PreparedStatement p=c.prepareStatement("INSERT INTO activity_logs(user_id,activity_type,description) VALUES(?,?,?)")){p.setLong(1,uid);p.setString(2,type);p.setString(3,description);p.executeUpdate();}
    }
    private boolean validEmail(String email){return email!=null&&email.matches("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");}
}
