package com.yagay.common.sdk.config;

import com.yagay.hook.CommonEarlyConfig;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;

/** Single-writer, bounded typed configuration journal. No credentials or business databases.
 * The owning app supplies the private location and validates its authenticated IPC at the boundary. */
public final class YConfigStore {
    private static final int MAGIC=0x59434631, VERSIONED_MAGIC=0x59434632, LIMIT=1024*1024, MAX_KEYS=256;
    public record Snapshot(long revision,CommonEarlyConfig values) {}
    public enum Result { COMMITTED, UNCHANGED, STALE }
    /** Immutable, explicitly versioned configuration contract. Defaults are part of identity. */
    public record Schema(String id,int version,Map<String,?> defaults){
        public Schema{
            if(id==null||!id.matches("[A-Za-z0-9_.-]{1,100}")||version<1)
                throw new IllegalArgumentException("schema identity");
            defaults=validated(defaults,null);
            fingerprint(id,version,defaults);
        }
    }
    /** Explicit transform for an old key; same-name/same-type fields need no rule.
     * Transforms must be deterministic and side-effect free; preview may evaluate them. */
    @FunctionalInterface public interface ValueTransform{Object apply(Object value);}
    public record SchemaStep(int fromVersion,Schema target,Map<String,String> rename,
            Set<String> drop,Map<String,ValueTransform> convert){
        public SchemaStep{
            Objects.requireNonNull(target);Objects.requireNonNull(rename);Objects.requireNonNull(drop);Objects.requireNonNull(convert);
            if(fromVersion<1||target.version()<=fromVersion||rename.size()>MAX_KEYS||drop.size()>MAX_KEYS||convert.size()>MAX_KEYS)
                throw new IllegalArgumentException("schema step");
            rename=Collections.unmodifiableMap(new LinkedHashMap<>(rename));
            drop=Collections.unmodifiableSet(new HashSet<>(drop));
            convert=Collections.unmodifiableMap(new LinkedHashMap<>(convert));
        }
    }
    public record SchemaPreview(long revision,int fromVersion,int toVersion,int steps,int retained,
                                int renamed,int dropped,int converted,int added){}
    /** A different valid schema/generation is not corruption: never "recover" it with an old writer. */
    public static final class SchemaMismatch extends IOException{
        private SchemaMismatch(){super("configuration schema or generation changed");}
    }
    private record Raw(long revision,String tag,long epoch,Map<String,Object> values){}
    private record SchemaPlan(Schema target,Map<String,Object> values,SchemaPreview preview){}
    // Avoid opening/closing competing lock channels inside the same JVM (some OSes
    // release that process's other locks when a channel closes).
    private static final java.util.concurrent.locks.ReentrantLock WRITER_GATE=new java.util.concurrent.locks.ReentrantLock();
    private final Path file, previous, lockFile;
    private final Map<String,Object> defaults;
    private Snapshot snapshot;
    private final boolean preserveOtherKeys;
    private final Schema schema;
    private final String schemaTag;
    private final long schemaEpoch;
    private boolean retired;
    public YConfigStore(File privateFile,Map<String,?> defaultValues)throws IOException {
        this(privateFile,defaultValues,false);
    }

    YConfigStore(File privateFile,Map<String,?> defaultValues,boolean preserveOtherKeys)throws IOException {
        this(privateFile,defaultValues,preserveOtherKeys,null);
    }
    /** Opt in on a separate private journal path. Legacy journals are not silently rewritten. */
    public static YConfigStore openVersioned(File privateFile,Schema schema)throws IOException{
        Objects.requireNonNull(schema);
        return new YConfigStore(privateFile,schema.defaults(),false,schema);
    }
    private YConfigStore(File privateFile,Map<String,?> defaultValues,boolean preserveOtherKeys,Schema schema)throws IOException {
        this.preserveOtherKeys=preserveOtherKeys;this.schema=schema;
        schemaTag=schema==null?null:fingerprint(schema.id(),schema.version(),schema.defaults());
        file=privateFile.toPath().toAbsolutePath(); previous=file.resolveSibling(file.getFileName()+".previous");lockFile=file.resolveSibling(file.getFileName()+".lock");
        defaults=validated(defaultValues,null);
        if(defaults.size()>MAX_KEYS)throw new IllegalArgumentException("key limit");
        Raw raw=Files.exists(file)?readRaw(file):null;
        if(raw!=null&&!Objects.equals(raw.tag(),schemaTag))throw new SchemaMismatch();
        schemaEpoch=raw==null?0:raw.epoch();
        snapshot=raw==null?new Snapshot(0,new CommonEarlyConfig(defaults)):decodeRaw(raw);
    }
    /** Persisted generation, not an app version. Changes even when rolling back to an older schema. */
    public long schemaEpoch(){
        if(schema==null)throw new IllegalStateException("not a versioned journal");
        return schemaEpoch;
    }
    private static String fingerprint(String id,int version,Map<String,?> defaults){
        try{
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            try(DataOutputStream out=new DataOutputStream(bytes)){
                out.writeUTF(id);out.writeInt(version);
                out.write(encode(new Snapshot(0,new CommonEarlyConfig(defaults)),null,0));
            }
            StringBuilder hex=new StringBuilder();
            for(byte b:digest(bytes.toByteArray()))hex.append(String.format(Locale.ROOT,"%02x",b&255));
            return hex.toString();
        }catch(IOException failure){throw new IllegalArgumentException("invalid schema size",failure);}
    }
    private static Map<String,Object> validated(Map<String,?> values,Map<String,Object> schema) {
        Objects.requireNonNull(values);
        if(values.size()>MAX_KEYS)throw new IllegalArgumentException("key limit");
        Map<String,Object> copy=new TreeMap<>();
        for(var entry:values.entrySet()){
            String key=entry.getKey();Object value=entry.getValue();
            if(key==null||!key.matches("[A-Za-z0-9_.-]{1,100}")||value==null||
                !(value instanceof Boolean||value instanceof Integer||value instanceof Long||
                  value instanceof Float f&&Float.isFinite(f)||value instanceof String s&&s.length()<=8192))
                throw new IllegalArgumentException("invalid configuration");
            if(schema!=null&&(!schema.containsKey(key)||!schema.get(key).getClass().equals(value.getClass())))
                throw new IllegalArgumentException("unknown key or wrong type");
            copy.put(key,value);
        }
        return Collections.unmodifiableMap(copy);
    }
    public synchronized Snapshot snapshot(){return snapshot;}

    /** Prevent an unloaded owner from changing the configuration of a later generation. */
    public synchronized void retireWriter(){retired=true;}

    private void requireWriter()throws IOException{
        if(retired)throw new IOException("configuration writer retired");
    }
    /** Refresh local view without modifying disk. Refuse rollback or same-revision conflicts. */
    public synchronized Snapshot refresh()throws IOException{
        Snapshot disk=Files.exists(file)?decode(file):new Snapshot(0,new CommonEarlyConfig(defaults));
        if(disk.revision()<snapshot.revision()||disk.revision()==snapshot.revision()&&
            !disk.values().snapshot().equals(snapshot.values().snapshot()))throw new IOException("configuration revision conflict");
        snapshot=disk;return snapshot;
    }
    @FunctionalInterface private interface Locked<T>{T run()throws IOException;}
    private <T> T withWriterLock(T busy,Locked<T> operation)throws IOException{
        if(!WRITER_GATE.tryLock())return busy;
        try{
            Files.createDirectories(file.getParent());
            try(var channel=java.nio.channels.FileChannel.open(lockFile,StandardOpenOption.CREATE,StandardOpenOption.WRITE)){
                java.nio.channels.FileLock lock;
                try{lock=channel.tryLock();}catch(java.nio.channels.OverlappingFileLockException held){return busy;}
                if(lock==null)return busy;
                try(lock){return operation.run();}
            }
        }finally{WRITER_GATE.unlock();}
    }
    /** Patch declared keys using disk revision CAS and a cooperative private-file writer lock.
     * STALE also covers a busy writer; refresh/retry off the UI thread. External legacy writers
     * which bypass this lock still require a single authoritative writer. */
    public synchronized Result patch(long expected,Map<String,?> changes)throws IOException {
        requireWriter();
        return withWriterLock(Result.STALE,()->{
            refresh();
            if(expected!=snapshot.revision())return Result.STALE;
            Map<String,Object> next=new TreeMap<>(snapshot.values().snapshot());next.putAll(validated(changes,defaults));
            if(next.equals(snapshot.values().snapshot()))return Result.UNCHANGED;
            commit(next);return Result.COMMITTED;
        });
    }
    /** Counts only; never exposes legacy values or key names in diagnostics. */
    public record MigrationPreview(int mapped,int ignored){}
    private record LegacyPlan(Map<String,Object> patch,int ignored){}
    private LegacyPlan legacyPlan(Map<String,?> legacy,Map<String,String> mappings){
        Objects.requireNonNull(legacy);Objects.requireNonNull(mappings);
        if(legacy.size()>1024||mappings.size()>MAX_KEYS)throw new IllegalArgumentException("legacy migration limit");
        Set<String> destinations=new HashSet<>();
        Map<String,Object> changes=new TreeMap<>();
        for(var entry:mappings.entrySet()){
            String source=entry.getKey(),target=entry.getValue();
            if(source==null||source.isEmpty()||source.length()>256||target==null||
                !defaults.containsKey(target)||!destinations.add(target))
                throw new IllegalArgumentException("invalid or ambiguous migration mapping");
            if(legacy.containsKey(source))changes.put(target,legacy.get(source));
        }
        return new LegacyPlan(validated(changes,defaults),legacy.size()-changes.size());
    }
    /** Explicit allowlisted import preview, no file writes, no value conversion or guessing. */
    public synchronized MigrationPreview previewLegacy(Map<String,?> legacy,Map<String,String> mappings){
        LegacyPlan plan=legacyPlan(legacy,mappings);
        return new MigrationPreview(plan.patch().size(),plan.ignored());
    }
    /** Import only into a previously uninitialized journal. Even a same-default
     * nonempty import consumes revision zero; repeat and competing writers cannot overwrite it.
     * The caller owns acquisition of the legacy snapshot; source is never modified. */
    public synchronized Result importLegacy(Map<String,?> legacy,Map<String,String> mappings)throws IOException{
        requireWriter();
        LegacyPlan plan=legacyPlan(legacy,mappings);
        return withWriterLock(Result.STALE,()->{
            refresh();
            if(snapshot.revision()!=0)return Result.STALE;
            if(plan.patch().isEmpty())return Result.UNCHANGED;
            Map<String,Object> next=new TreeMap<>(snapshot.values().snapshot());next.putAll(plan.patch());
            commit(next);return Result.COMMITTED;
        });
    }
    /** A bounded chain is planned entirely in memory; no partial schema updates are published. */
    private SchemaPlan schemaPlan(List<SchemaStep> chain){
        if(schema==null)throw new IllegalStateException("not a versioned journal");
        if(chain==null||chain.isEmpty()||chain.size()>32)throw new IllegalArgumentException("schema migration chain");
        List<SchemaStep> steps=new ArrayList<>(chain);
        Schema active=schema;
        Map<String,Object> current=new TreeMap<>(snapshot.values().snapshot());
        int retained=0,renamed=0,dropped=0,converted=0,added=0;
        for(SchemaStep step:steps){
            if(step==null||step.fromVersion()!=active.version()||!active.id().equals(step.target().id()))
                throw new IllegalArgumentException("schema migration gap");
            if(!current.keySet().containsAll(step.rename().keySet())||!current.keySet().containsAll(step.drop())||
                !current.keySet().containsAll(step.convert().keySet()))
                throw new IllegalArgumentException("unknown migration source");
            Map<String,Object> next=new TreeMap<>(validated(step.target().defaults(),null));
            Set<String> destinations=new HashSet<>();
            for(var field:current.entrySet()){
                String source=field.getKey();
                if(step.drop().contains(source)){
                    if(step.rename().containsKey(source)||step.convert().containsKey(source))
                        throw new IllegalArgumentException("conflicting migration rule");
                    dropped++;continue;
                }
                String target=step.rename().getOrDefault(source,source);
                if(target==null||!next.containsKey(target)||!destinations.add(target))
                    throw new IllegalArgumentException("missing or duplicate migration target");
                Object value=field.getValue();
                if(step.convert().containsKey(source)){
                    ValueTransform transform=step.convert().get(source);
                    if(transform==null)throw new IllegalArgumentException("missing migration transform");
                    try{value=transform.apply(value);}
                    catch(RuntimeException|LinkageError e){throw new IllegalArgumentException("migration transform failed");}
                    converted++;
                }
                if(value==null||value.getClass()!=next.get(target).getClass())
                    throw new IllegalArgumentException("explicit typed migration required");
                next.put(target,value);
                if(target.equals(source))retained++;else renamed++;
            }
            added+=next.size()-destinations.size();
            current=validated(next,validated(step.target().defaults(),null));active=step.target();
        }
        return new SchemaPlan(active,current,new SchemaPreview(snapshot.revision(),schema.version(),active.version(),
            steps.size(),retained,renamed,dropped,converted,added));
    }
    /** Counts only, against this instance's current snapshot. Apply rechecks disk revision under lock. */
    public synchronized SchemaPreview previewSchema(List<SchemaStep> chain){return schemaPlan(chain).preview();}
    public synchronized Result upgradeSchema(long expected,List<SchemaStep> chain)throws IOException{
        requireWriter();
        if(schema==null)throw new IllegalStateException("not a versioned journal");
        if(chain==null||chain.isEmpty()||chain.size()>32)throw new IllegalArgumentException("schema migration chain");
        List<SchemaStep> steps=new ArrayList<>(chain);
        return withWriterLock(Result.STALE,()->{
            refresh();if(snapshot.revision()!=expected)return Result.STALE;
            SchemaPlan plan=schemaPlan(steps);
            // Non-persisted initial settings have no durable old journal to restore.
            if(!Files.isRegularFile(file))throw new IOException("schema migration requires persisted configuration");
            publishSchema(plan.target(),plan.values());return Result.COMMITTED;
        });
    }
    /** Exact one-transition rollback. Caller confirms discarding post-migration values.
     * Revision and epoch strictly increase. Reopen the target schema after success. */
    public synchronized Result rollbackSchema(long expected,Schema target,boolean confirmed)throws IOException{
        if(!confirmed)return Result.UNCHANGED;
        requireWriter();Objects.requireNonNull(target);
        if(schema==null||!schema.id().equals(target.id()))throw new IllegalArgumentException("schema rollback identity");
        return withWriterLock(Result.STALE,()->{
            refresh();if(expected!=snapshot.revision())return Result.STALE;
            if(schemaEpoch==0)throw new IOException("no schema rollback point");
            Raw backup=readRaw(schemaBackup(schemaEpoch));
            if(backup.revision()!=schemaEpoch-1||
                !Objects.equals(backup.tag(),fingerprint(target.id(),target.version(),target.defaults())))
                throw new SchemaMismatch();
            Map<String,Object> values=validatedForExactSchema(backup.values(),validated(target.defaults(),null));
            publishSchema(target,values);return Result.COMMITTED;
        });
    }
    private Path schemaBackup(long epoch){return file.resolveSibling(file.getFileName()+".schema."+epoch+".previous");}
    private void publishSchema(Schema target,Map<String,?> values)throws IOException{
        if(snapshot.revision()==Long.MAX_VALUE)throw new IOException("revision exhausted");
        long nextEpoch=snapshot.revision()+1;
        String nextTag=fingerprint(target.id(),target.version(),target.defaults());
        Snapshot next=new Snapshot(nextEpoch,new CommonEarlyConfig(values));
        // Encode both before any write. Each epoch owns its backup, so a failed stage
        // cannot overwrite the backup referenced by the currently published journal.
        byte[] before=encode(snapshot,schemaTag,schemaEpoch),after=encode(next,nextTag,nextEpoch);
        Path backup=schemaBackup(nextEpoch);
        atomic(backup,before);
        boolean published=false;
        try{
            atomic(file,after);published=true;retired=true;
        }finally{
            if(!published)try{Files.deleteIfExists(backup);}catch(IOException ignored){}
        }
        if(schemaEpoch>0)try{Files.deleteIfExists(schemaBackup(schemaEpoch));}catch(IOException ignored){}
    }
    public synchronized Result reset(long expected,Collection<String> keys)throws IOException{
        Map<String,Object> values=new TreeMap<>();
        for(String key:keys){if(!defaults.containsKey(key))throw new IllegalArgumentException("unknown key");values.put(key,defaults.get(key));}
        return patch(expected,values);
    }
    /** Explicit recovery, creates a new revision instead of rolling the revision backwards. */
    public synchronized boolean restorePrevious(long expected,boolean confirmed)throws IOException{
        if(!confirmed)return false;
        requireWriter();
        return withWriterLock(false,()->{
            // A live owner can explicitly recover from a corrupt/missing current file using its
            // last known revision, but must never overwrite a newer valid writer revision.
            Snapshot disk=null;
            try{if(Files.exists(file))disk=decode(file);}catch(SchemaMismatch changed){throw changed;}catch(IOException corrupt){/* explicit recovery below */}
            // A versioned writer may restore only while the active generation is
            // readable and matches its epoch. A corrupt/missing journal is not evidence.
            if(schema!=null&&disk==null)return false;
            if(disk!=null){
                if(disk.revision()<snapshot.revision()||disk.revision()==snapshot.revision()&&
                    !disk.values().snapshot().equals(snapshot.values().snapshot()))return false;
                snapshot=disk;
            }
            if(expected!=snapshot.revision()||!Files.isRegularFile(previous))return false;
            Snapshot old;try{old=decode(previous);}catch(SchemaMismatch changed){return false;}if(old.revision()>=snapshot.revision())return false;
            commit(old.values().snapshot());return true;
        });
    }
    private void commit(Map<String,?> values)throws IOException{
        if(snapshot.revision()==Long.MAX_VALUE)throw new IOException("revision exhausted");
        Snapshot next=new Snapshot(snapshot.revision()+1,new CommonEarlyConfig(values));
        byte[] bytes=encode(next,schemaTag,schemaEpoch);
        if(Files.exists(file))atomic(previous,encode(snapshot,schemaTag,schemaEpoch));
        atomic(file,bytes);snapshot=next;
    }
    private static byte[] encode(Snapshot s,String tag,long epoch)throws IOException{
        ByteArrayOutputStream buffer=new ByteArrayOutputStream();
        try(DataOutputStream out=new DataOutputStream(buffer)){
            out.writeInt(tag==null?MAGIC:VERSIONED_MAGIC);out.writeLong(s.revision());
            if(tag!=null){out.writeUTF(tag);out.writeLong(epoch);}
            Map<String,Object> values=new TreeMap<>(s.values().snapshot());out.writeInt(values.size());
            for(var entry:values.entrySet()){
                out.writeUTF(entry.getKey());Object v=entry.getValue();
                if(v instanceof Boolean b){out.writeByte(1);out.writeBoolean(b);}
                else if(v instanceof Integer n){out.writeByte(2);out.writeInt(n);}
                else if(v instanceof Long n){out.writeByte(3);out.writeLong(n);}
                else if(v instanceof Float n){out.writeByte(4);out.writeFloat(n);}
                else {out.writeByte(5);out.writeUTF((String)v);}
                if(buffer.size()>LIMIT-32)throw new IOException("configuration too large");
            }
        }
        byte[] payload=buffer.toByteArray();buffer.write(digest(payload));return buffer.toByteArray();
    }
    private Snapshot decode(Path source)throws IOException{return decodeRaw(readRaw(source));}
    private Snapshot decodeRaw(Raw raw)throws IOException{
        if(!Objects.equals(raw.tag(),schemaTag)||raw.epoch()!=schemaEpoch)throw new SchemaMismatch();
        if(schema!=null)return new Snapshot(raw.revision(),new CommonEarlyConfig(validatedForExactSchema(raw.values(),defaults)));
        Map<String,Object> next=new TreeMap<>(defaults);
        try{
            if(preserveOtherKeys){
                for(var entry:validated(raw.values(),null).entrySet()){
                    Object defaultValue=defaults.get(entry.getKey());
                    if(defaultValue!=null&&!defaultValue.getClass().equals(entry.getValue().getClass()))
                        throw new IOException("configuration value type changed");
                    next.put(entry.getKey(),entry.getValue());
                }
                if(next.size()>MAX_KEYS)throw new IOException("configuration key limit");
            }else next.putAll(validated(raw.values(),defaults));
            return new Snapshot(raw.revision(),new CommonEarlyConfig(next));
        }catch(IllegalArgumentException bad){throw new IOException("configuration schema mismatch",bad);}
    }
    private static Map<String,Object> validatedForExactSchema(Map<String,?> values,Map<String,Object> defaults)throws IOException{
        if(!values.keySet().equals(defaults.keySet()))throw new SchemaMismatch();
        try{return validated(values,defaults);}catch(IllegalArgumentException bad){throw new SchemaMismatch();}
    }
    private static Raw readRaw(Path source)throws IOException{
        if(Files.size(source)>LIMIT)throw new IOException("configuration too large");
        // Read through an explicit bound: a file can change between size() and open().
        ByteArrayOutputStream buffer=new ByteArrayOutputStream();
        try(InputStream input=Files.newInputStream(source)){
            byte[] chunk=new byte[8192];
            for(int n;(n=input.read(chunk))!=-1;){
                if(n==0||n>LIMIT-buffer.size())throw new IOException("configuration too large");
                buffer.write(chunk,0,n);
            }
        }
        byte[] bytes=buffer.toByteArray();
        if(bytes.length<48||bytes.length>LIMIT)throw new IOException("invalid configuration size");
        byte[] payload=Arrays.copyOf(bytes,bytes.length-32);
        if(!MessageDigest.isEqual(digest(payload),Arrays.copyOfRange(bytes,bytes.length-32,bytes.length)))throw new IOException("configuration checksum");
        try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(payload))){
            int magic=in.readInt();
            if(magic!=MAGIC&&magic!=VERSIONED_MAGIC)throw new IOException("configuration format");
            long rev=in.readLong();
            String tag=magic==VERSIONED_MAGIC?in.readUTF():null;long epoch=tag==null?0:in.readLong();
            int count=in.readInt();
            if(rev<0||count<0||count>MAX_KEYS||epoch<0||epoch>rev||
                tag!=null&&!tag.matches("[a-f0-9]{64}"))throw new IOException("configuration header");
            Map<String,Object> values=new TreeMap<>();
            for(int i=0;i<count;i++){
                String key=in.readUTF();Object value=switch(in.readUnsignedByte()){
                    case 1->in.readBoolean();case 2->in.readInt();case 3->in.readLong();case 4->in.readFloat();case 5->in.readUTF();default->throw new IOException("configuration type");
                };
                if(values.put(key,value)!=null)throw new IOException("duplicate key");
            }
            if(in.read()!=-1)throw new IOException("trailing configuration");
            return new Raw(rev,tag,epoch,validated(values,null));
        }catch(IllegalArgumentException bad){throw new IOException("configuration schema mismatch",bad);}
    }
    private static byte[] digest(byte[] payload)throws IOException{
        try{return MessageDigest.getInstance("SHA-256").digest(payload);}catch(NoSuchAlgorithmException e){throw new IOException(e);}
    }
    private static void atomic(Path target,byte[] bytes)throws IOException{
        Files.createDirectories(target.getParent());Path tmp=Files.createTempFile(target.getParent(),"ycfg-",".tmp");
        try{
            try(FileOutputStream out=new FileOutputStream(tmp.toFile())){out.write(bytes);out.getFD().sync();}
            Files.move(tmp,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{Files.deleteIfExists(tmp);}
    }
}
