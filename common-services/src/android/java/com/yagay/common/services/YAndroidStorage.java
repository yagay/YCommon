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
}
