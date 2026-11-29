package com.pathfinder.utils;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

/** Manual MySQL dump/restore helper. Requires MySQL command-line tools on PATH. */
public final class DatabaseBackupService {
    private DatabaseBackupService() {}
    private record DbConfig(String host, String port, String database, String user, String password) {}

    private static DbConfig config() throws IOException {
        Path file=Path.of("config","app.properties");
        if(!Files.isRegularFile(file)) throw new IOException("Missing config/app.properties.");
        Properties p=new Properties(); try(InputStream in=Files.newInputStream(file)){p.load(in);}
        String url=p.getProperty("db.url","").trim();
        Matcher m=Pattern.compile("^jdbc:mysql://([^/:?]+)(?::(\\d+))?/([^?;]+).*$").matcher(url);
        if(!m.matches()) throw new IOException("db.url must use jdbc:mysql://host:port/database format.");
        String db=m.group(3); if(db.contains("/")) throw new IOException("Invalid database name in db.url.");
        String user=p.getProperty("db.user","").trim(); if(user.isEmpty()) throw new IOException("db.user is missing.");
        return new DbConfig(m.group(1),m.group(2)==null?"3306":m.group(2),db,user,p.getProperty("db.password",""));
    }

    public static void backup(Path destination) throws IOException, InterruptedException {
        DbConfig c=config(); Path target=destination.toAbsolutePath();
        if(target.getParent()!=null) Files.createDirectories(target.getParent());
        List<String> cmd=List.of("mysqldump","--host="+c.host,"--port="+c.port,"--user="+c.user,"--single-transaction","--routines","--triggers","--default-character-set=utf8mb4",c.database);
        ProcessBuilder pb=new ProcessBuilder(cmd).redirectOutput(target.toFile()).redirectErrorStream(false);
        pb.environment().put("MYSQL_PWD",c.password); Process process;
        try{process=pb.start();}catch(IOException e){Files.deleteIfExists(target);throw new IOException("Could not start mysqldump. Install MySQL command-line tools and add them to PATH.",e);}
        String error; try(InputStream err=process.getErrorStream()){error=new String(err.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);} int code=process.waitFor();
        if(code!=0||!Files.exists(target)||Files.size(target)==0){Files.deleteIfExists(target);throw new IOException("MySQL backup failed (exit "+code+"): "+error);}
    }

    public static void restore(Path source) throws IOException, InterruptedException {
        if(!Files.isRegularFile(source)||Files.size(source)==0) throw new IOException("Select a non-empty SQL backup file.");
        DbConfig c=config();
        List<String> cmd=List.of("mysql","--host="+c.host,"--port="+c.port,"--user="+c.user,"--default-character-set=utf8mb4",c.database);
        ProcessBuilder pb=new ProcessBuilder(cmd).redirectInput(source.toFile()).redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectErrorStream(false);
        pb.environment().put("MYSQL_PWD",c.password); Process process;
        try{process=pb.start();}catch(IOException e){throw new IOException("Could not start mysql client. Install MySQL command-line tools and add them to PATH.",e);}
        String error; try(InputStream err=process.getErrorStream()){error=new String(err.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);} int code=process.waitFor();
        if(code!=0) throw new IOException("MySQL restore failed (exit "+code+"): "+error);
    }
}
