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
    public static final int DEFAULT_UTF8_LIMIT = 8 * 1024 * 1024;

    /** Write a bounded UTF-8 document (for example YBackupCodec output) to a user-selected SAF URI. */
    public static void writeUtf8(ContentResolver resolver,Uri destination,String text)throws IOException{
        writeUtf8(resolver,destination,text,DEFAULT_UTF8_LIMIT);
    }
    /** Write a bounded UTF-8 document; size is checked before the destination is opened or truncated. */
    public static void writeUtf8(ContentResolver resolver,Uri destination,String text,int maxBytes)throws IOException{
        if(!"content".equals(destination.getScheme()))throw new IllegalArgumentException("SAF content URI required");
        if(text==null)throw new IllegalArgumentException("text required");
        if(maxBytes<1||maxBytes>64*1024*1024)throw new IllegalArgumentException("text limit");
        validateUtf8Text(text,maxBytes);
        byte[] encoded=text.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if(encoded.length>maxBytes)throw new IOException("backup limit");
        try(OutputStream stream=resolver.openOutputStream(destination,"wt")){
            if(stream==null)throw new IOException("backup destination unavailable");
            stream.write(encoded);
        }
    }
    static void validateUtf8Text(String text,int maxBytes)throws IOException{
        if(text==null)throw new IllegalArgumentException("text required");
        if(maxBytes<1||maxBytes>64*1024*1024)throw new IllegalArgumentException("text limit");
        if(text.length()>maxBytes)throw new IOException("backup limit");
    }
    /** Read a bounded UTF-8 document from SAF; oversized, empty or malformed streams fail closed. */
    public static String readUtf8(ContentResolver resolver,Uri source,int maxBytes)throws IOException{
        if(!"content".equals(source.getScheme()))throw new IllegalArgumentException("SAF content URI required");
        if(maxBytes<1||maxBytes>64*1024*1024)throw new IllegalArgumentException("text limit");
        try(InputStream stream=resolver.openInputStream(source)){
            if(stream==null)throw new IOException("backup source unavailable");
            ByteArrayOutputStream data=new ByteArrayOutputStream();byte[] buf=new byte[8192];
            for(int n;(n=stream.read(buf))!=-1;){
                if(n==0)continue;
                if(n>maxBytes-data.size())throw new IOException("backup limit");
                data.write(buf,0,n);
            }
            if(data.size()==0)throw new IOException("backup source empty");
            return decodeUtf8(data.toByteArray());
        }
    }
    static String decodeUtf8(byte[] data)throws IOException{
        if(data==null||data.length==0)throw new IOException("backup source empty");
        try{
            java.nio.charset.CharsetDecoder decoder=java.nio.charset.StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT);
            return decoder.decode(java.nio.ByteBuffer.wrap(data)).toString();
        }catch(java.nio.charset.CharacterCodingException invalid){
            throw new IOException("invalid UTF-8",invalid);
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
