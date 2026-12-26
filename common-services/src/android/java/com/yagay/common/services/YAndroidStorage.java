package com.yagay.common.services;

import android.content.ContentResolver;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import java.io.*;
import java.util.*;

/** Actual platform adapters for caller-owned SQLite and user-selected document/backup destinations. */
public final class YAndroidStorage {
    private YAndroidStorage(){}
    public static YDataMigration.Transaction sqlite(SQLiteDatabase db){
        Objects.requireNonNull(db);
        return new YDataMigration.Transaction(){
            public int version(){return db.getVersion();}
            public void begin(){db.beginTransaction();}
            public void setVersion(int version){db.setVersion(version);}
            public void commit(){db.setTransactionSuccessful();db.endTransaction();}
            public void rollback(){if(db.inTransaction())db.endTransaction();}
        };
    }
    public static void writeBackup(ContentResolver resolver,Uri destination,BackupCoordinator.Backup backup)throws IOException{
        if(!"content".equals(destination.getScheme()))throw new IllegalArgumentException("SAF content URI required");
        try(OutputStream stream=resolver.openOutputStream(destination,"wt")){
            if(stream==null)throw new IOException("backup destination unavailable");
            BackupCoordinator.write(stream,backup);
        }
    }
    public static BackupCoordinator.Backup readBackup(ContentResolver resolver,Uri source,String project)throws IOException{
        if(!"content".equals(source.getScheme()))throw new IllegalArgumentException("SAF content URI required");
        try(InputStream stream=resolver.openInputStream(source)){
            if(stream==null)throw new IOException("backup source unavailable");
            return BackupCoordinator.read(stream,project);
        }
    }
    /** Password backup via existing authenticated envelope. Worker-only; bounded in-memory format. */
    public static void writeEncryptedBackup(ContentResolver resolver,Uri destination,BackupCoordinator.Backup backup,char[] password)throws IOException,java.security.GeneralSecurityException{
        if(!"content".equals(destination.getScheme()))throw new IllegalArgumentException("SAF content URI required");
        ByteArrayOutputStream encoded=new ByteArrayOutputStream();BackupCoordinator.write(encoded,backup);
        byte[] plain=encoded.toByteArray(),cipher=null;
        try{
            cipher=BackupCoordinator.encrypt(plain,password);
            try(OutputStream out=resolver.openOutputStream(destination,"wt")){if(out==null)throw new IOException("backup destination unavailable");out.write(cipher);}
        }finally{Arrays.fill(plain,(byte)0);if(cipher!=null)Arrays.fill(cipher,(byte)0);}
    }
    public static BackupCoordinator.Backup readEncryptedBackup(ContentResolver resolver,Uri source,String project,char[] password)throws IOException,java.security.GeneralSecurityException{
        if(!"content".equals(source.getScheme()))throw new IllegalArgumentException("SAF content URI required");
        byte[] cipher,plain=null;
        try(InputStream in=resolver.openInputStream(source)){
            if(in==null)throw new IOException("backup source unavailable");
            ByteArrayOutputStream data=new ByteArrayOutputStream();byte[] buf=new byte[8192];
            for(int n;(n=in.read(buf))!=-1;){if(n==0||n>65*1024*1024+48-data.size())throw new IOException("backup limit");data.write(buf,0,n);}
            cipher=data.toByteArray();
        }
        try{plain=BackupCoordinator.decrypt(cipher,password);return BackupCoordinator.read(new ByteArrayInputStream(plain),project);}
        finally{Arrays.fill(cipher,(byte)0);if(plain!=null)Arrays.fill(plain,(byte)0);}
    }

    /** Stream a caller-owned file into a user-selected SAF document. No URI permissions requested here. */
    public static long writeEncryptedStream(ContentResolver resolver,Uri destination,InputStream source,char[] password,long maxBytes)
            throws IOException,java.security.GeneralSecurityException{
        if(!"content".equals(destination.getScheme()))throw new IllegalArgumentException("SAF content URI required");
        try(OutputStream out=resolver.openOutputStream(destination,"wt")){
            if(out==null)throw new IOException("backup destination unavailable");
            return BackupCoordinator.encryptStream(source,out,password,maxBytes);
        }
    }
    /** Complete authentication before replacing a caller-owned private staging file. */
    public static long readEncryptedStream(ContentResolver resolver,Uri source,File privateDestination,char[] password,long maxBytes)
            throws IOException,java.security.GeneralSecurityException{
        if(!"content".equals(source.getScheme()))throw new IllegalArgumentException("SAF content URI required");
        try(InputStream in=resolver.openInputStream(source)){
            if(in==null)throw new IOException("backup source unavailable");
            return BackupCoordinator.decryptStreamToFile(in,privateDestination,password,maxBytes);
        }
    }
}
