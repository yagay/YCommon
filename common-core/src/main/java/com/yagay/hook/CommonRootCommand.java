package com.yagay.hook;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.regex.Pattern;

/** Explicit, opt-in root command runner. Call off the UI thread; never pass untrusted shell text.
 * The consumer owns command allowlists, user confirmation and Android user/profile policy. */
public final class CommonRootCommand {
    private CommonRootCommand(){}
    public enum Status { SUCCESS, EXIT_ERROR, TIMEOUT, INTERRUPTED, UNAVAILABLE }
    public record Result(Status status,int exitCode,String output,boolean truncated){
        public boolean ok(){return status==Status.SUCCESS;}
    }
    private record Capture(String text,boolean truncated){}
    private static final int MAX_BYTES=2*1024*1024;
    private static final Pattern PACKAGE=Pattern.compile("[A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z][A-Za-z0-9_]*)+");
    public static boolean validPackage(String pkg){return pkg!=null&&pkg.length()<=255&&PACKAGE.matcher(pkg).matches();}
    /** Only the default binary or an absolute safe path ending in /su is accepted. */
    public static boolean isSafeSuBinary(String path){
        return path!=null&&(path.equals("su")||(path.length()<=240&&path.startsWith("/")&&path.endsWith("/su")
            &&path.matches("/[A-Za-z0-9_./-]{2,240}")&&!path.contains("..")&&!path.contains("//")));
    }
    public static Result run(String trustedCommand,int timeoutSeconds,int limit,boolean tail){
        return run("su",trustedCommand,timeoutSeconds,limit,tail);
    }
    /** Caller-selected su binary must pass {@link #isSafeSuBinary(String)}; argv is not passed through a shell. */
    public static Result run(String suBinary,String trustedCommand,int timeoutSeconds,int limit,boolean tail){
        if(!isSafeSuBinary(suBinary))throw new IllegalArgumentException("invalid su executable");
        if(trustedCommand==null||trustedCommand.trim().isEmpty()||trustedCommand.length()>8192)
            throw new IllegalArgumentException("invalid command");
        return execute(new String[]{suBinary,"-c",trustedCommand},timeoutSeconds,limit,tail);
    }
    static Result execute(String[] argv,int timeoutSeconds,int limit,boolean tail){
        if(timeoutSeconds<1||timeoutSeconds>60||limit<1||limit>MAX_BYTES)throw new IllegalArgumentException("invalid capture bounds");
        Process process=null;
        ExecutorService worker=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"common-command-capture");t.setDaemon(true);return t;});
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(timeoutSeconds);
        try{
            process=new ProcessBuilder(argv).redirectErrorStream(true).start();
            process.getOutputStream().close();
            final Process active=process;
            Future<Capture> capture=worker.submit(()->{try(InputStream in=active.getInputStream()){return capture(in,limit,tail);}});
            long left=Math.max(0,deadline-System.nanoTime());
            if(!process.waitFor(left,TimeUnit.NANOSECONDS))return failure(Status.TIMEOUT);
            int exit=process.exitValue();
            Capture result=capture.get(Math.max(0,deadline-System.nanoTime()),TimeUnit.NANOSECONDS);
            return new Result(exit==0?Status.SUCCESS:Status.EXIT_ERROR,exit,result.text(),result.truncated());
        }catch(InterruptedException e){Thread.currentThread().interrupt();return failure(Status.INTERRUPTED);}
        catch(TimeoutException e){return failure(Status.TIMEOUT);}
        catch(Exception e){return failure(Status.UNAVAILABLE);}
        finally{
            if(process!=null){
                if(process.isAlive())process.destroyForcibly();
                try{process.getInputStream().close();}catch(IOException ignored){}
            }
            worker.shutdownNow();
        }
    }
    private static Result failure(Status status){return new Result(status,-1,"",false);}
    private static Capture capture(InputStream in,int limit,boolean tail)throws IOException{
        byte[] ring=new byte[limit],buf=new byte[8192];int count=0,position=0;boolean truncated=false;
        for(int n;(n=in.read(buf))!=-1;){
            if(n==0)continue;
            if(n>limit-count)truncated=true;
            if(!tail){int copy=Math.min(n,limit-count);System.arraycopy(buf,0,ring,count,copy);count+=copy;}
            else {
                int from=Math.max(0,n-limit),len=n-from;
                if(n>=limit){System.arraycopy(buf,from,ring,0,limit);position=0;count=limit;}
                else{int first=Math.min(len,limit-position);System.arraycopy(buf,from,ring,position,first);System.arraycopy(buf,from+first,ring,0,len-first);position=(position+len)%limit;count=Math.min(limit,count+len);}
            }
        }
        if(tail&&count==limit&&position!=0){byte[] ordered=new byte[count];int first=limit-position;System.arraycopy(ring,position,ordered,0,first);System.arraycopy(ring,0,ordered,first,position);ring=ordered;}
        return new Capture(new String(ring,0,count,StandardCharsets.UTF_8),truncated);
    }
    public static boolean authorized(){Result r=run("id -u",10,128,false);return r.ok()&&r.output().trim().equals("0");}
    /** Explicit caller-confirmed operation on a caller-allowlisted package, current Android user only. */
    public static Result stopPackage(String pkg,java.util.Set<String> allowed,boolean confirmed){
        if(!confirmed||!validPackage(pkg)||!allowed.contains(pkg))throw new IllegalArgumentException("package not authorized");
        if(!authorized())return failure(Status.UNAVAILABLE);
        return run("am force-stop --user current "+pkg,15,1024,false);
    }
}
