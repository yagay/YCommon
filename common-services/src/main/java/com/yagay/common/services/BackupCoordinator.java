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
    /** Exact delta with explicit deletions and base/target identities. Old merge-only delta() is unchanged.
     * Hashes identify snapshots; authenticate the envelope separately before restore. */
    public record Increment(String baseHash,String targetHash,Backup changes,Set<String> removed){
        public Increment {
            if(baseHash==null||targetHash==null||!baseHash.matches("[a-f0-9]{64}")||!targetHash.matches("[a-f0-9]{64}"))
                throw new IllegalArgumentException("snapshot identity");
            Objects.requireNonNull(changes);
            if(removed.size()>4096)throw new IllegalArgumentException("removal limit");
            Set<String> copy=new TreeSet<>();
            for(String name:removed){if(changes.records.containsKey(key(name)))throw new IllegalArgumentException("changed and removed");copy.add(name);}
            removed=Collections.unmodifiableSet(copy);
        }
    }
    public static String snapshotHash(Backup backup)throws IOException{
        try{
            MessageDigest hash=MessageDigest.getInstance("SHA-256");
            try(DataOutputStream out=new DataOutputStream(new DigestOutputStream(new OutputStream(){
                @Override public void write(int b){}
                @Override public void write(byte[] bytes,int start,int count){}
            },hash))){
                out.writeUTF(backup.project());out.writeInt(backup.schema());out.writeInt(backup.records.size());
                for(var entry:new TreeMap<>(backup.records).entrySet()){
                    out.writeUTF(entry.getKey());out.writeInt(entry.getValue().length);out.write(entry.getValue());
                }
            }
            StringBuilder result=new StringBuilder(64);
            for(byte b:hash.digest())result.append(String.format(Locale.ROOT,"%02x",b&255));
            return result.toString();
        }catch(NoSuchAlgorithmException e){throw new IOException(e);}
    }
    public static Increment increment(Backup current,Backup previous)throws IOException{
        Backup changed=delta(current,previous);
        Set<String> removed=new TreeSet<>(previous.records.keySet());removed.removeAll(current.records.keySet());
        return new Increment(snapshotHash(previous),snapshotHash(current),changed,removed);
    }
    /** Reconstruct and verify the complete target before passing it to existing restore(). */
    public static Backup applyIncrement(Backup base,Increment increment)throws IOException{
        Backup changes=increment.changes();
        if(!base.project().equals(changes.project())||base.schema()!=changes.schema()||!snapshotHash(base).equals(increment.baseHash()))
            throw new IOException("increment base mismatch");
        Map<String,byte[]> records=new TreeMap<>(base.records);
        for(String removed:increment.removed())if(records.remove(removed)==null)throw new IOException("unknown removed record");
        records.putAll(changes.records);
        Backup result;
        try{result=new Backup(base.project(),base.schema(),records);}
        catch(IllegalArgumentException limit){throw new IOException("increment bounds",limit);}
        if(!snapshotHash(result).equals(increment.targetHash()))throw new IOException("increment target mismatch");
        return result;
    }
    /** Portable exact delta format YBI1; same stream-ownership convention as write/read. */
    public static void writeIncrement(OutputStream target,Increment increment)throws IOException{
        try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(target))){
            out.writeInt(0x59424931);out.writeUTF(increment.baseHash());out.writeUTF(increment.targetHash());out.writeInt(increment.removed().size());
            for(String removed:increment.removed())out.writeUTF(removed);
            write(new FilterOutputStream(out){@Override public void write(byte[] b,int off,int len)throws IOException{out.write(b,off,len);}@Override public void close()throws IOException{flush();}},increment.changes());
        }
    }
    public static Increment readIncrement(InputStream source,String project)throws IOException{
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(source))){
            if(in.readInt()!=0x59424931)throw new IOException("increment format");
            String base=in.readUTF(),target=in.readUTF();int count=in.readInt();
            if(count<0||count>4096)throw new IOException("removal limit");
            Set<String> removed=new TreeSet<>();
            for(int i=0;i<count;i++)if(!removed.add(key(in.readUTF())))throw new IOException("duplicate removal");
            return new Increment(base,target,read(new FilterInputStream(in){@Override public void close(){}},project),removed);
        }catch(IllegalArgumentException malformed){throw new IOException("invalid increment",malformed);}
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
    private static final int STREAM_CHUNK=64*1024;
    private static final long STREAM_LIMIT=64L*1024*1024*1024;

    /**
     * Streaming password envelope YBE2, independent of the original YBE1 byte-array format.
     * Each chunk is authenticated with its sequence and length, plus an authenticated end marker.
     * Caller streams are not closed. Use a temporary destination if partial writes are unacceptable.
     */
    public static long encryptStream(InputStream source,OutputStream target,char[] password,long maxBytes)
            throws IOException,GeneralSecurityException{
        validateStream(password,maxBytes);
        byte[] header=new byte[28];header[0]='Y';header[1]='B';header[2]='E';header[3]=2;
        byte[] random=new byte[24];new SecureRandom().nextBytes(random);System.arraycopy(random,0,header,4,random.length);
        SecretKeySpec key=streamKey(password,header);
        DataOutputStream out=new DataOutputStream(target);out.write(header);
        byte[] buffer=new byte[STREAM_CHUNK];long total=0;int index=0;
        try{
            for(;;){
                int n=source.read(buffer);
                if(n<0)break;
                if(n==0||n>maxBytes-total)throw new IOException("stream backup bounds");
                // InputStream may return short reads; pack them to bound frame count.
                while(n<buffer.length){
                    int more=source.read(buffer,n,buffer.length-n);
                    if(more<0)break;
                    if(more==0||more>maxBytes-total-n)throw new IOException("stream backup bounds");
                    n+=more;
                }
                out.writeInt(n);out.write(streamCipher(Cipher.ENCRYPT_MODE,key,header,index++,n).doFinal(buffer,0,n));total+=n;
            }
            out.writeInt(0);out.write(streamCipher(Cipher.ENCRYPT_MODE,key,header,index,0).doFinal());
            out.flush();return total;
        }finally{Arrays.fill(buffer,(byte)0);}
    }

    /**
     * Authenticate the complete stream into an owner-private sibling temporary file, then atomically
     * replace the destination. Tampering, incorrect password, truncation and I/O errors preserve
     * the existing file. The caller owns the restored data and transaction; no business import.
     */
    public static long decryptStreamToFile(InputStream source,java.io.File privateDestination,char[] password,long maxBytes)
            throws IOException,GeneralSecurityException{
        validateStream(password,maxBytes);
        DataInputStream in=new DataInputStream(source);
        byte[] header=new byte[28];in.readFully(header);
        if(header[0]!='Y'||header[1]!='B'||header[2]!='E'||header[3]!=2)throw new IOException("stream backup format");
        SecretKeySpec key=streamKey(password,header);
        java.nio.file.Path target=privateDestination.toPath().toAbsolutePath();
        java.nio.file.Path temp=java.nio.file.Files.createTempFile(target.getParent(),"yc-restore-",".tmp");
        long total=0;int index=0;boolean shortChunk=false;
        try{
            try(FileOutputStream file=new FileOutputStream(temp.toFile())){
                for(;;){
                    int n=in.readInt();
                    if(n<0||n>STREAM_CHUNK||n>maxBytes-total||(n>0&&shortChunk))
                        throw new IOException("stream backup bounds");
                    byte[] ciphertext=new byte[n+16];in.readFully(ciphertext);
                    byte[] plain=streamCipher(Cipher.DECRYPT_MODE,key,header,index++,n).doFinal(ciphertext);
                    try{
                        if(plain.length!=n)throw new IOException("stream backup length");
                        if(n==0){if(in.read()!=-1)throw new IOException("stream backup trailing data");break;}
                        file.write(plain);total+=n;shortChunk=n<STREAM_CHUNK;
                    }finally{Arrays.fill(plain,(byte)0);}
                }
                file.getFD().sync();
            }
            java.nio.file.Files.move(temp,target,java.nio.file.StandardCopyOption.ATOMIC_MOVE,java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            return total;
        }finally{java.nio.file.Files.deleteIfExists(temp);}
    }
    private static void validateStream(char[] password,long maxBytes){
        if(password==null||password.length==0||password.length>1024||maxBytes<0||maxBytes>STREAM_LIMIT)
            throw new IllegalArgumentException("stream backup bounds");
    }
    private static SecretKeySpec streamKey(char[] password,byte[] header)throws GeneralSecurityException{
        PBEKeySpec spec=new PBEKeySpec(password,Arrays.copyOfRange(header,4,20),310000,256);byte[] key=null;
        try{key=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();return new SecretKeySpec(key,"AES");}
        finally{spec.clearPassword();if(key!=null)Arrays.fill(key,(byte)0);}
    }
    private static Cipher streamCipher(int mode,SecretKeySpec key,byte[] header,int index,int length)throws GeneralSecurityException{
        byte[] nonce=java.nio.ByteBuffer.allocate(12).put(header,20,8).putInt(index).array();
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode,key,new GCMParameterSpec(128,nonce));cipher.updateAAD(header);
        cipher.updateAAD(java.nio.ByteBuffer.allocate(8).putInt(index).putInt(length).array());return cipher;
    }

    private static Cipher cipher(int mode,char[] password,byte[] salt,byte[] iv)throws GeneralSecurityException{
        PBEKeySpec spec=new PBEKeySpec(password,salt,310000,256);byte[] key=null;
        try{
            key=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(mode,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,iv));return cipher;
        }finally{spec.clearPassword();if(key!=null)Arrays.fill(key,(byte)0);}
    }
}
