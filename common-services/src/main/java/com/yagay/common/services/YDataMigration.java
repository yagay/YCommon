package com.yagay.common.services;

import java.util.*;

/** Optional database adapter contract (SQLite/Room/other owner). All migrations + schema update
 * must execute inside the caller's single durable transaction. No deletion fallback. */
public final class YDataMigration {
    private YDataMigration(){}
    public interface Transaction {
        int version()throws Exception;
        void begin()throws Exception;
        void setVersion(int version)throws Exception;
        void commit()throws Exception;
        void rollback()throws Exception;
    }
    @FunctionalInterface public interface Step {void apply(Transaction transaction)throws Exception;}
    public static boolean migrate(Transaction db,int target,Map<Integer,Step> migrations)throws Exception{
        Objects.requireNonNull(db);Objects.requireNonNull(migrations);
        if(target<1)throw new IllegalArgumentException("version");
        db.begin();
        try{
            int from=db.version();
            if(from<1||from>target||target-from>1000)throw new IllegalArgumentException("unsupported version");
            for(int v=from;v<target;v++)if(!migrations.containsKey(v)||migrations.get(v)==null)throw new IllegalStateException("missing migration "+v);
            for(int v=from;v<target;v++){migrations.get(v).apply(db);db.setVersion(v+1);}
            db.commit();return from!=target;
        }catch(Exception|LinkageError e){
            try{db.rollback();}catch(Exception|LinkageError rollback){if(rollback!=e)e.addSuppressed(rollback);}
            throw e;
        }
    }
}
