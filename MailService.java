package com.pathfinder.utils;
import javax.mail.*;import javax.mail.internet.*;import java.nio.file.*;import java.io.*;import java.util.*;
public final class MailService {
 private static final Properties CFG=new Properties(); static{Path p=Path.of("config","app.properties");if(Files.exists(p))try(InputStream in=Files.newInputStream(p)){CFG.load(in);}catch(IOException e){throw new ExceptionInInitializerError(e);}}
 private MailService(){}
 public static void sendOtp(String recipient,String otp)throws MessagingException{ sendOtp(recipient,otp,"PathFinder password reset OTP"); }
 public static void sendOtp(String recipient,String otp,String subject)throws MessagingException{
  String host=CFG.getProperty("smtp.host"),port=CFG.getProperty("smtp.port","587"),username=CFG.getProperty("smtp.username"),password=CFG.getProperty("smtp.app_password"),from=CFG.getProperty("smtp.from",username);
  if(host==null||username==null||password==null||password.isBlank())throw new MessagingException("SMTP is not configured. Set smtp.host, smtp.username and smtp.app_password in config/app.properties.");
  Properties props=new Properties();props.put("mail.smtp.auth","true");props.put("mail.smtp.starttls.enable","true");props.put("mail.smtp.host",host);props.put("mail.smtp.port",port);
  Session session=Session.getInstance(props,new Authenticator(){protected PasswordAuthentication getPasswordAuthentication(){return new PasswordAuthentication(username,password);}});
  Message msg=new MimeMessage(session);msg.setFrom(new InternetAddress(from));msg.setRecipients(Message.RecipientType.TO,InternetAddress.parse(recipient));msg.setSubject(subject);msg.setText("Your PathFinder verification code is: "+otp+"\n\nIt expires in 5 minutes. If you did not request this, ignore this email.");Transport.send(msg);
 }
}
