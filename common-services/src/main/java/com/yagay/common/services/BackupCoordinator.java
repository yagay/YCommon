package com.yagay.common.services;

import java.io.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import javax.crypto.*;
import javax.crypto.spec.*;

/** Bounded portable backup envelope. Consumers own business validation, merge and atomic restore transactions. */
public final class BackupCoordinator {
    private BackupCoordinator(){}
    public record Backup(String project,int schema,Map<String,byte[]> records){
        public Backup {
            key(project);
            if(schema<1||records.size()>4096)throw new IllegalArgumentException("schema");
            records=copyRecords(records);
        }
        /** Each snapshot is defensive, including mutable record bytes. */
        @Override public Map<String,byte[]> records(){return copyRecords(records);}
    }
    private static Map<String,byte[]> copyRecords(Map<String,byte[]> input){
        Map<String,byte[]> copy=new LinkedHashMap<>();long total=0;
        for(var entry:input.entrySet()){
            byte[] bytes=Objects.requireNonNull(entry.getValue());total+=bytes.length;
            if(total>LIMIT)throw new IllegalArgumentException("backup limit");
            copy.put(key(entry.getKey()),bytes.clone());
        }
        return Collections.unmodifiableMap(copy);
    }
    public record Preview(int added,int changed,int unchanged,int absent){}
    @FunctionalInterface public interface Migration {Backup migrate(Backup input)throws Exception;}
    public interface RestoreTransaction {void stage(Backup backup)throws Exception;void commit()throws Exception;void rollback();}
    private static final int LIMIT=64*1024*1024;
    private static String key(String value){
        if(value==null||!value.matches("[A-Za-z0-9_.-]{1,100}")||value.equals(".")||value.equals(".."))throw new IllegalArgumentException("backup key");
        return value;
    }
    private static byte[] digest(byte[] data)throws IOException{
        try{return MessageDigest.getInstance("SHA-256").digest(data);}catch(NoSuchAlgorithmException e){throw new IOException(e);}
    }
    private static byte[] bounded(InputStream in,int max)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[8192];
        for(int n;(n=in.read(buf))!=-1;){if(n==0||n>max-out.size())throw new IOException("backup too large");out.write(buf,0,n);}
        return out.toByteArray();
    }
    public static void write(OutputStream target,Backup backup)throws IOException{
        if(backup.schema()<1||backup.records.size()>4096)throw new IllegalArgumentException("schema");
        long total=0;
        try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(target))){
            out.writeInt(0x59424131);out.writeUTF(key(backup.project()));out.writeInt(backup.schema());out.writeInt(backup.records.size());
            for(var entry:backup.records.entrySet()){
                byte[] bytes=Objects.requireNonNull(entry.getValue());total+=bytes.length;
                if(total>LIMIT)throw new IOException("backup limit");
                out.writeUTF(key(entry.getKey()));out.writeInt(bytes.length);out.write(digest(bytes));out.write(bytes);
            }
        }
    }
    public static Backup read(InputStream source,String project)throws IOException{
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(source))){
            if(in.readInt()!=0x59424131||!in.readUTF().equals(key(project)))throw new IOException("backup identity");
            int schema=in.readInt(),count=in.readInt(),total=0;
            if(schema<1||count<0||count>4096)throw new IOException("backup schema");
            Map<String,byte[]> map=new LinkedHashMap<>();
            for(int i=0;i<count;i++){
                String name=key(in.readUTF());int size=in.readInt();
                if(size<0||size>LIMIT-total||map.containsKey(name))throw new IOException("record bounds");total+=size;
                byte[] expected=new byte[32];in.readFully(expected);byte[] data=new byte[size];in.readFully(data);
                if(!MessageDigest.isEqual(expected,digest(data)))throw new IOException("record checksum");
                map.put(name,data);
            }
            if(in.read()!=-1)throw new IOException("trailing data");
            return new Backup(project,schema,Collections.unmodifiableMap(map));
        }catch(IllegalArgumentException malformed){throw new IOException("invalid backup record",malformed);}
    }
    public static Preview preview(Backup current,Backup incoming){
        if(!current.project().equals(incoming.project()))throw new IllegalArgumentException("project mismatch");
        int added=0,changed=0,unchanged=0,absent=0;
        for(var e:incoming.records.entrySet()){
            if(!current.records.containsKey(e.getKey()))added++;
            else if(Arrays.equals(current.records.get(e.getKey()),e.getValue()))unchanged++;
            else changed++;
        }
        for(String key:current.records.keySet())if(!incoming.records.containsKey(key))absent++;
        return new Preview(added,changed,unchanged,absent);
    }
    public static Backup delta(Backup current,Backup previous){
        if(!current.project().equals(previous.project())||current.schema()!=previous.schema())throw new IllegalArgumentException("backup identity");
        Map<String,byte[]> changes=new LinkedHashMap<>();
        for(var e:current.records.entrySet())if(!Arrays.equals(e.getValue(),previous.records.get(e.getKey())))changes.put(e.getKey(),e.getValue());
        return new Backup(current.project(),current.schema(),Collections.unmodifiableMap(changes)); // merge-only delta
    }
    public static Backup migrate(Backup backup,int target,Map<Integer,Migration> steps)throws Exception{
        while(backup.schema()<target){
            Migration step=steps.get(backup.schema());if(step==null)throw new IOException("missing migration");
            Backup next=step.migrate(backup);
            if(next.schema()!=backup.schema()+1||!next.project().equals(backup.project()))throw new IOException("invalid migration");
            backup=next;
        }
        if(backup.schema()!=target)throw new IOException("unsupported schema");return backup;
    }
    public static void restore(Backup backup,boolean confirmed,RestoreTransaction transaction)throws Exception{
        if(!confirmed)throw new IllegalArgumentException("restore not confirmed");
        try{transaction.stage(backup);transaction.commit();}catch(Exception|LinkageError e){try{transaction.rollback();}catch(RuntimeException|LinkageError rollback){if(rollback!=e)e.addSuppressed(rollback);}throw e;}
    }
    /** Optional password envelope, authenticated before any restore data is exposed. */
    public static byte[] encrypt(byte[] plain,char[] password)throws GeneralSecurityException{
        if(plain.length>LIMIT+1024*1024||password.length==0)throw new IllegalArgumentException("encryption bounds");
        byte[] salt=new byte[16],iv=new byte[12];SecureRandom rng=new SecureRandom();rng.nextBytes(salt);rng.nextBytes(iv);
        byte[] header=new byte[32];header[0]='Y';header[1]='B';header[2]='E';header[3]=1;System.arraycopy(salt,0,header,4,16);System.arraycopy(iv,0,header,20,12);
        Cipher cipher=cipher(Cipher.ENCRYPT_MODE,password,salt,iv);cipher.updateAAD(header);
        byte[] encoded=cipher.doFinal(plain);byte[] result=Arrays.copyOf(header,header.length+encoded.length);System.arraycopy(encoded,0,result,header.length,encoded.length);return result;
    }
    public static byte[] decrypt(byte[] encoded,char[] password)throws GeneralSecurityException{
        if(encoded.length<48||encoded.length>LIMIT+1024*1024+48||encoded[0]!='Y'||encoded[1]!='B'||encoded[2]!='E'||encoded[3]!=1||password.length==0)throw new IllegalArgumentException("envelope");
        byte[] header=Arrays.copyOf(encoded,32);Cipher cipher=cipher(Cipher.DECRYPT_MODE,password,Arrays.copyOfRange(header,4,20),Arrays.copyOfRange(header,20,32));
        cipher.updateAAD(header);return cipher.doFinal(encoded,32,encoded.length-32);
    }
    private static Cipher cipher(int mode,char[] password,byte[] salt,byte[] iv)throws GeneralSecurityException{
        PBEKeySpec spec=new PBEKeySpec(password,salt,310000,256);byte[] key=null;
        try{
            key=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(mode,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,iv));return cipher;
        }finally{spec.clearPassword();if(key!=null)Arrays.fill(key,(byte)0);}
    }
}
