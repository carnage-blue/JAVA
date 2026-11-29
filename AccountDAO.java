package com.pathfinder.dao;

import com.pathfinder.database.DBConnection;
import com.pathfinder.utils.MailService;
import org.mindrot.jbcrypt.BCrypt;
import java.security.SecureRandom;
import java.sql.*;
import java.util.Locale;

public class AccountDAO {
    public String email(long userId) throws SQLException {
        try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("SELECT email FROM users WHERE user_id=?")){p.setLong(1,userId);try(ResultSet r=p.executeQuery()){if(!r.next())throw new SQLException("Account not found.");return r.getString(1);}}
    }
    public void requestEmailChange(long userId,String newEmail,String currentPassword) throws Exception {
        String target=newEmail==null?"":newEmail.trim().toLowerCase(Locale.ROOT);
        if(!target.matches("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$"))throw new IllegalArgumentException("Enter a valid email address.");
        String oldEmail,hash;
        try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("SELECT email,password_hash FROM users WHERE user_id=? AND role='STUDENT'")){p.setLong(1,userId);try(ResultSet r=p.executeQuery()){if(!r.next())throw new SQLException("Student account not found.");oldEmail=r.getString(1);hash=r.getString(2);}}
        if(!BCrypt.checkpw(currentPassword,hash))throw new IllegalArgumentException("Current password is incorrect.");
        try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("SELECT 1 FROM users WHERE email=? AND user_id<>?")){p.setString(1,target);p.setLong(2,userId);try(ResultSet r=p.executeQuery()){if(r.next())throw new IllegalArgumentException("That email is already in use.");}}
        String otp=String.format(Locale.ROOT,"%06d",new SecureRandom().nextInt(1_000_000));
        try(Connection c=DBConnection.getConnection()) {
            c.setAutoCommit(false);
            try {
                try(PreparedStatement rate=c.prepareStatement("SELECT COUNT(*) FROM otp_tokens WHERE user_id=? AND purpose='EMAIL_CHANGE' AND created_at>DATE_SUB(NOW(),INTERVAL 60 SECOND)")) {
                    rate.setLong(1,userId);
                    try(ResultSet r=rate.executeQuery()){r.next();if(r.getInt(1)>0)throw new IllegalArgumentException("Please wait 60 seconds before requesting another verification code.");}
                }
                try(PreparedStatement u=c.prepareStatement("INSERT INTO student_profiles(user_id,email_change_pending) VALUES(?,?) ON DUPLICATE KEY UPDATE email_change_pending=VALUES(email_change_pending)")) {
                    u.setLong(1,userId);u.setString(2,target);u.executeUpdate();
                }
                try(PreparedStatement invalidate=c.prepareStatement("UPDATE otp_tokens SET is_used=TRUE WHERE user_id=? AND purpose='EMAIL_CHANGE' AND is_used=FALSE")) {
                    invalidate.setLong(1,userId);invalidate.executeUpdate();
                }
                try(PreparedStatement t=c.prepareStatement("INSERT INTO otp_tokens(user_id,purpose,target_email,otp_hash,expires_at) VALUES(?,'EMAIL_CHANGE',?,?,DATE_ADD(NOW(),INTERVAL 5 MINUTE))")) {
                    t.setLong(1,userId);t.setString(2,target);t.setString(3,BCrypt.hashpw(otp,BCrypt.gensalt(10)));t.executeUpdate();
                }
                c.commit();
            } catch(Exception e){c.rollback();throw e;}
        }
        try { MailService.sendOtp(target,otp,"PathFinder email change verification"); } catch(Exception e){throw new Exception("Verification email could not be sent. Check SMTP settings: "+e.getMessage(),e);}
    }
    public void verifyEmailChange(long userId,String otp) throws Exception {
        long otpId;String hash,target;int attempts;
        String q="SELECT otp_id,otp_hash,target_email,failed_attempts FROM otp_tokens WHERE user_id=? AND purpose='EMAIL_CHANGE' AND is_used=FALSE AND expires_at>NOW() ORDER BY created_at DESC LIMIT 1";
        try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement(q)){p.setLong(1,userId);try(ResultSet r=p.executeQuery()){if(!r.next())throw new IllegalArgumentException("Verification code is invalid or expired.");otpId=r.getLong(1);hash=r.getString(2);target=r.getString(3);attempts=r.getInt(4);}}
        if(attempts>=5)throw new IllegalArgumentException("Attempt limit reached. Request a new code.");
        if(otp==null||!BCrypt.checkpw(otp.trim(),hash)){try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("UPDATE otp_tokens SET failed_attempts=failed_attempts+1 WHERE otp_id=?")){p.setLong(1,otpId);p.executeUpdate();}throw new IllegalArgumentException("Incorrect verification code.");}
        try(Connection c=DBConnection.getConnection()){c.setAutoCommit(false);try(PreparedStatement u=c.prepareStatement("UPDATE users SET email=? WHERE user_id=?");PreparedStatement p=c.prepareStatement("UPDATE student_profiles SET email_change_pending=NULL WHERE user_id=?");PreparedStatement t=c.prepareStatement("UPDATE otp_tokens SET is_used=TRUE WHERE otp_id=?");PreparedStatement l=c.prepareStatement("INSERT INTO activity_logs(user_id,activity_type,description) VALUES(?,'EMAIL_CHANGED','Student email address changed')")){u.setString(1,target);u.setLong(2,userId);u.executeUpdate();p.setLong(1,userId);p.executeUpdate();t.setLong(1,otpId);t.executeUpdate();l.setLong(1,userId);l.executeUpdate();c.commit();}catch(Exception e){c.rollback();throw e;}}
    }
    public void updatePicture(long userId,String path) throws SQLException {try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("UPDATE users SET profile_picture_path=? WHERE user_id=?")){p.setString(1,path);p.setLong(2,userId);p.executeUpdate();}}
    public String picture(long userId)throws SQLException{try(Connection c=DBConnection.getConnection();PreparedStatement p=c.prepareStatement("SELECT profile_picture_path FROM users WHERE user_id=?")){p.setLong(1,userId);try(ResultSet r=p.executeQuery()){return r.next()?r.getString(1):null;}}}
    public void deleteStudent(long userId,String password) throws SQLException {
        try(Connection c=DBConnection.getConnection()) {
            c.setAutoCommit(false);
            try {
                String passwordHash;
                try(PreparedStatement p=c.prepareStatement("SELECT password_hash,role FROM users WHERE user_id=? FOR UPDATE")) {
                    p.setLong(1,userId);
                    try(ResultSet r=p.executeQuery()) {
                        if(!r.next()||!"STUDENT".equals(r.getString("role")))throw new SQLException("Only student accounts can be deleted here.");
                        passwordHash=r.getString("password_hash");
                    }
                }
                if(password==null||!BCrypt.checkpw(password,passwordHash))throw new SecurityException("Password confirmation failed.");
                try(PreparedStatement l=c.prepareStatement("INSERT INTO activity_logs(user_id,activity_type,description) VALUES(?,'ACCOUNT_DELETED','Student account permanently deleted')")) {
                    l.setLong(1,userId);l.executeUpdate();
                }
                try(PreparedStatement d=c.prepareStatement("DELETE FROM users WHERE user_id=? AND role='STUDENT'")) {
                    d.setLong(1,userId);
                    if(d.executeUpdate()!=1)throw new SQLException("Student account could not be deleted.");
                }
                c.commit();
            } catch(SQLException|RuntimeException e) {
                try{c.rollback();}catch(SQLException rollbackError){e.addSuppressed(rollbackError);}
                throw e;
            }
        }
    }
}
