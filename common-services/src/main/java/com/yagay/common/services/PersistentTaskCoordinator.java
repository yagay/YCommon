package com.yagay.common.services;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Single authoritative process owns this journal. Host supplies idempotent operation/verification and Android scheduling. */
public final class PersistentTaskCoordinator implements AutoCloseable {
    public enum State { QUEUED,RUNNING,VERIFYING,SUCCEEDED,FAILED,PAUSED,CANCELLED,NEEDS_REVIEW }
    public record Task(String id,String kind,String reference,State state,int progress,int attempts,String code){}
    public interface Control {boolean cancelled();void progress(int percent);}
    /** Optional durable checkpoint support. Token is an opaque non-secret reference owned by the caller. */
    public interface CheckpointControl extends Control {
        String checkpoint();
        boolean saveCheckpoint(String reference,int percent);
    }
    public interface Handler {
        void execute(Task task,Control control)throws Exception;
        boolean verify(Task task)throws Exception;
    }
    private final File journal;
    private final JournalLease writerLease;
    /** Keep the lock channel open until the last active worker exits, even after close(). */
    private boolean leaseReleased;
    private static final Set<Path> OWNED_JOURNALS=new HashSet<>();
    private static final class JournalLease implements AutoCloseable {
        final Path path;
        final java.nio.channels.FileChannel channel;
        final java.nio.channels.FileLock lock;
        private JournalLease(Path path,java.nio.channels.FileChannel channel,java.nio.channels.FileLock lock){
            this.path=path;this.channel=channel;this.lock=lock;
        }
        static JournalLease acquire(File journal)throws IOException{
            Path path=journal.toPath().resolveSibling(journal.getName()+".owner");
            Files.createDirectories(path.getParent());
            synchronized(OWNED_JOURNALS){
                if(!OWNED_JOURNALS.add(path))throw new IOException("journal already owned");
                java.nio.channels.FileChannel c=null;
                try{
                    c=java.nio.channels.FileChannel.open(path,StandardOpenOption.CREATE,StandardOpenOption.WRITE);
                    var lock=c.tryLock();
                    if(lock==null)throw new IOException("journal already owned");
                    return new JournalLease(path,c,lock);
                }catch(IOException|RuntimeException e){
                    if(c!=null)try{c.close();}catch(IOException close){e.addSuppressed(close);}
                    OWNED_JOURNALS.remove(path);
                    if(e instanceof java.nio.channels.OverlappingFileLockException)throw new IOException("journal already owned",e);
                    throw e;
                }
            }
        }
        public void close()throws IOException{
            synchronized(OWNED_JOURNALS){
                try{lock.release();}finally{channel.close();OWNED_JOURNALS.remove(path);}
            }
        }
    }
    private final ExecutorService workers;
    private final int parallelism;
    private final Map<String,Task> tasks=new LinkedHashMap<>();
    private final Map<String,String> checkpoints=new HashMap<>();
    private final Map<String,Handler> handlers=new HashMap<>();
    private final Set<String> active=new HashSet<>();
    private final Consumer<Task> observer;
    private boolean closed;
    private boolean journalFailed;
    public PersistentTaskCoordinator(File privateJournal,int parallelism,Consumer<Task> observer)throws IOException{
        if(parallelism<1||parallelism>16)throw new IllegalArgumentException("parallelism");
        this.parallelism=parallelism; journal=Objects.requireNonNull(privateJournal).getCanonicalFile();this.observer=Objects.requireNonNull(observer);
        writerLease=JournalLease.acquire(journal);
        try{load();}catch(IOException|RuntimeException|Error failure){
            try{writerLease.close();}catch(IOException close){failure.addSuppressed(close);}throw failure;
        }
        workers=Executors.newFixedThreadPool(parallelism);
    }
    private static String token(String value){
        if(value==null||!value.matches("[A-Za-z0-9_.:-]{1,128}"))throw new IllegalArgumentException("id");
        return value;
    }
    public synchronized void register(String kind,Handler handler){if(closed||journalFailed)throw new IllegalStateException("task store unavailable");handlers.put(token(kind),Objects.requireNonNull(handler));pump();}
    public synchronized Task enqueue(String id,String kind,String reference){
        if(closed||journalFailed)throw new IllegalStateException("task store unavailable");
        Task t=new Task(token(id),token(kind),token(reference),State.QUEUED,0,0,"queued");
        if(tasks.containsKey(id)){
            Task old=tasks.get(id);
            if(!old.kind().equals(kind)||!old.reference().equals(reference))throw new IllegalArgumentException("task identity conflict");
            return old;
        }
        if(tasks.size()>=4096)throw new IllegalStateException("task store unavailable");
        publish(t);pump();return t;
    }
    public synchronized List<Task> snapshot(){return Collections.unmodifiableList(new ArrayList<>(tasks.values()));}
    /** A pending task with no registered handler is not running. This exposes actual scheduler ownership. */
    public synchronized String checkpoint(String id){return checkpoints.get(id);}
    public synchronized int activeCount(){return active.size();}
    public synchronized boolean journalHealthy(){return !journalFailed;}
    /** Wait only for workers already owned by this scheduler, not for unregistered queued work.
     * Call on a worker, not the UI thread or inside an operation callback. */
    public synchronized boolean awaitIdle(long timeoutMillis)throws InterruptedException{
        if(timeoutMillis<0||timeoutMillis>60000)throw new IllegalArgumentException("timeout");
        long deadline=System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        while(!active.isEmpty()){
            long remaining=deadline-System.nanoTime();
            if(remaining<=0)return false;
            TimeUnit.NANOSECONDS.timedWait(this,remaining);
        }
        return true;
    }
    public synchronized boolean pause(String id){return stop(id,State.PAUSED);}
    public synchronized boolean cancel(String id){return stop(id,State.CANCELLED);}
    private boolean stop(String id,State state){
        Task t=tasks.get(id);
        if(closed||journalFailed||t==null||t.state()==State.SUCCEEDED||t.state()==State.CANCELLED)return false;
        publish(change(t,state,t.progress(),t.attempts(),state.name()));return true;
    }
    /** Explicit replay after interruption or ambiguous side effect. Caller confirms idempotency. */
    public synchronized boolean resume(String id,boolean confirmed){
        Task t=tasks.get(id);
        if(!confirmed||closed||journalFailed||active.contains(id)||t==null||t.attempts()==Integer.MAX_VALUE||t.state()==State.SUCCEEDED||t.state()==State.CANCELLED)return false;
        publish(change(t,State.QUEUED,t.progress(),t.attempts(),"resumed"));pump();return true;
    }
    /** Only retry an explicitly reviewed, idempotent task and enforce a caller-defined attempt budget. */
    public synchronized boolean retry(String id,boolean confirmed,int maxAttempts){
        if(maxAttempts<1||maxAttempts>100)throw new IllegalArgumentException("attempt budget");
        Task t=tasks.get(id);
        if(t==null||t.attempts()>=maxAttempts||!(t.state()==State.FAILED||t.state()==State.NEEDS_REVIEW||t.state()==State.PAUSED))return false;
        return resume(id,confirmed);
    }
    public synchronized boolean forget(String id){
        Task t=tasks.get(id);if(closed||journalFailed||t==null||active.contains(id)||t.state()==State.QUEUED)return false;
        String checkpoint=checkpoints.remove(id);tasks.remove(id);try{persist();}catch(IOException e){tasks.put(id,t);if(checkpoint!=null)checkpoints.put(id,checkpoint);journalFailed=true;throw new UncheckedIOException(e);}return true;
    }
    private void pump(){
        if(closed||journalFailed)return;
        for(Task t:tasks.values()){
            if(active.size()>=parallelism)break;
            if(t.state()!=State.QUEUED||!handlers.containsKey(t.kind())||!active.add(t.id()))continue;
            Handler handler=handlers.get(t.kind());
            workers.execute(new OwnedRun(t.id(),handler));
        }
    }
    private final class OwnedRun implements Runnable {
        private final String id;private final Handler handler;
        OwnedRun(String id,Handler handler){this.id=id;this.handler=handler;}
        @Override public void run(){PersistentTaskCoordinator.this.run(id,handler);}
    }
    private void run(String id,Handler handler){
        try{
            Task initial;
            synchronized(this){
                Task t=tasks.get(id);if(closed||journalFailed||t==null||t.state()!=State.QUEUED)return;
                if(t.attempts()==Integer.MAX_VALUE){publish(change(t,State.NEEDS_REVIEW,t.progress(),t.attempts(),"attempt_exhausted"));return;}
                initial=change(t,State.RUNNING,t.progress(),t.attempts()+1,"running");publish(initial);
                // A synchronous observer may cancel, pause, or close during the transition.
                if(closed||journalFailed||tasks.get(id)!=initial)return;
            }
            var controlOpen=new java.util.concurrent.atomic.AtomicBoolean(true);
            try{handler.execute(initial,new CheckpointControl(){
                public boolean cancelled(){synchronized(PersistentTaskCoordinator.this){Task t=tasks.get(id);return !controlOpen.get()||closed||journalFailed||t==null||t.attempts()!=initial.attempts()||t.state()!=State.RUNNING;}}
                public String checkpoint(){synchronized(PersistentTaskCoordinator.this){return checkpoints.get(id);}}
                public boolean saveCheckpoint(String reference,int pct){synchronized(PersistentTaskCoordinator.this){
                    Task t=tasks.get(id);
                    if(!controlOpen.get()||closed||journalFailed||t==null||t.attempts()!=initial.attempts()||t.state()!=State.RUNNING)return false;
                    String next=token(reference);
                    if(pct<0||pct>99||pct<t.progress())throw new IllegalArgumentException("checkpoint progress");
                    String previous=checkpoints.put(id,next);
                    try{publish(change(t,State.RUNNING,pct,t.attempts(),"checkpoint"));}
                    catch(UncheckedIOException failed){if(previous==null)checkpoints.remove(id);else checkpoints.put(id,previous);throw failed;}
                    return true;
                }}
                public void progress(int pct){synchronized(PersistentTaskCoordinator.this){
                    Task t=tasks.get(id);if(controlOpen.get()&&!closed&&!journalFailed&&t!=null&&t.attempts()==initial.attempts()&&t.state()==State.RUNNING&&Math.min(99,pct)>t.progress())publish(change(t,State.RUNNING,Math.min(99,pct),t.attempts(),"progress"));
                }}
            });}finally{controlOpen.set(false);}
            Task verifying;
            synchronized(this){Task t=tasks.get(id);if(closed||journalFailed||t.state()!=State.RUNNING)return;verifying=change(t,State.VERIFYING,t.progress(),t.attempts(),"verifying");publish(verifying);if(closed||journalFailed||tasks.get(id)!=verifying)return;}
            boolean verified=handler.verify(verifying);
            synchronized(this){Task t=tasks.get(id);if(!closed&&!journalFailed&&t.state()==State.VERIFYING)publish(change(t,verified?State.SUCCEEDED:State.NEEDS_REVIEW,verified?100:t.progress(),t.attempts(),verified?"verified":"unconfirmed"));}
        }catch(Exception|LinkageError error){
            if(error instanceof InterruptedException)Thread.currentThread().interrupt();
            synchronized(this){Task t=tasks.get(id);if(!closed&&!journalFailed&&t!=null&&(t.state()==State.RUNNING||t.state()==State.VERIFYING))publish(change(t,State.NEEDS_REVIEW,t.progress(),t.attempts(),error.getClass().getSimpleName()));}
        }finally{synchronized(this){active.remove(id);pump();releaseIfClosed();notifyAll();}}
    }
    private static Task change(Task t,State state,int progress,int attempts,String code){return new Task(t.id(),t.kind(),t.reference(),state,progress,attempts,code);}
    private void publish(Task t){
        Task previous=tasks.put(t.id(),t);
        try{persist();}catch(IOException e){if(previous==null)tasks.remove(t.id());else tasks.put(t.id(),previous);journalFailed=true;throw new UncheckedIOException(e);}
        try{observer.accept(t);}catch(RuntimeException|LinkageError ignored){}
    }
    private void load()throws IOException{
        if(!journal.exists())return;
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(journal)))){
            int magic=in.readInt();if(magic!=0x59544131&&magic!=0x59544132)throw new IOException("task schema");
            int n=in.readInt();if(n<0||n>4096)throw new IOException("task count");
            for(int i=0;i<n;i++){
                Task t=new Task(token(in.readUTF()),token(in.readUTF()),token(in.readUTF()),State.valueOf(in.readUTF()),in.readInt(),in.readInt(),in.readUTF());
                if(t.state()==State.RUNNING||t.state()==State.VERIFYING)t=change(t,State.NEEDS_REVIEW,t.progress(),t.attempts(),"interrupted");
                if(t.progress()<0||t.progress()>100||t.attempts()<0||tasks.put(t.id(),t)!=null)throw new IOException("invalid task journal");
                if(magic==0x59544132&&in.readBoolean())checkpoints.put(t.id(),token(in.readUTF()));
            }
            if(in.read()!=-1)throw new IOException("trailing task journal");
        }catch(IllegalArgumentException failure){throw new IOException("invalid task journal",failure);}
        persist();
    }
    private void persist()throws IOException{
        Path target=journal.toPath().toAbsolutePath();Files.createDirectories(target.getParent());
        Path temp=Files.createTempFile(target.getParent(),"ytask-",".tmp");
        try{
            try(FileOutputStream stream=new FileOutputStream(temp.toFile());DataOutputStream out=new DataOutputStream(new BufferedOutputStream(stream))){
                boolean v2=!checkpoints.isEmpty();out.writeInt(v2?0x59544132:0x59544131);out.writeInt(tasks.size());
                for(Task t:tasks.values()){out.writeUTF(t.id());out.writeUTF(t.kind());out.writeUTF(t.reference());out.writeUTF(t.state().name());out.writeInt(t.progress());out.writeInt(t.attempts());out.writeUTF(t.code());if(v2){String checkpoint=checkpoints.get(t.id());out.writeBoolean(checkpoint!=null);if(checkpoint!=null)out.writeUTF(checkpoint);}}
                out.flush();stream.getFD().sync();
            }
            Files.move(temp,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{Files.deleteIfExists(temp);}
    }
    private void releaseIfClosed(){
        if(!closed||!active.isEmpty()||leaseReleased)return;
        leaseReleased=true;
        try{writerLease.close();}catch(IOException e){journalFailed=true;}
    }
    public synchronized void close(){closed=true;for(Runnable pending:workers.shutdownNow())if(pending instanceof OwnedRun run)active.remove(run.id);releaseIfClosed();notifyAll();}
}
