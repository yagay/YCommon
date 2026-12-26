package com.yagay.hook;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Opt-in process startup marker. Interrupted startup is evidence, not proof of a crash.
 * Do not auto-disable features merely because Android killed a process. */
public final class StartupRecovery {
    public record Evidence(int interruptedStarts,String lastFeature,boolean safeModeSuggested){}
    private final File marker;
    private final int threshold;
    private int interrupted;
    private String lastFeature="";
    private boolean starting;
    public StartupRecovery(File privateMarker,int threshold){
        marker=Objects.requireNonNull(privateMarker);
        if(threshold<2||threshold>10)throw new IllegalArgumentException("threshold");
        this.threshold=threshold;
    }
    public synchronized Evidence begin()throws IOException{
        if(marker.isFile()){
            try(DataInputStream in=new DataInputStream(new FileInputStream(marker))){
                if(in.readInt()!=0x59535231)throw new IOException("startup marker schema");
                interrupted=in.readBoolean()?Math.min(100,in.readInt()+1):0;
                if(interrupted>0)lastFeature=in.readUTF();
            }
        }
        Evidence result=new Evidence(interrupted,lastFeature,interrupted>=threshold);
        starting=true;write();return result;
    }
    public synchronized void beforeFeature(String code)throws IOException{
        if(!starting)return;
        if(code==null||!code.matches("[A-Za-z0-9_.-]{1,100}"))throw new IllegalArgumentException("feature id");
        lastFeature=code;write();
    }
    public synchronized void startupConfirmed()throws IOException{
        starting=false;interrupted=0;lastFeature="";write();
    }
    public synchronized void resetAfterConfirmation(boolean confirmed)throws IOException{
        if(!confirmed)throw new IllegalArgumentException("confirmation required");
        startupConfirmed();
    }
    private void write()throws IOException{
        Path file=marker.toPath().toAbsolutePath();Files.createDirectories(file.getParent());
        Path tmp=Files.createTempFile(file.getParent(),"ystart-",".tmp");
        try{
            try(FileOutputStream stream=new FileOutputStream(tmp.toFile());DataOutputStream out=new DataOutputStream(stream)){
                out.writeInt(0x59535231);out.writeBoolean(starting);out.writeInt(interrupted);out.writeUTF(lastFeature);out.flush();stream.getFD().sync();
            }
            Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
        }finally{Files.deleteIfExists(tmp);}
    }
}
