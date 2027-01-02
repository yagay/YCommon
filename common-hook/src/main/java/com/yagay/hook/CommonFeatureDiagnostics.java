package com.yagay.hook;

import com.yagay.hook.internal.Api29;

import java.util.*;
import java.util.function.Predicate;

/** Process-local, bounded diagnostic state; no host content, URLs or user-entered rules. */
public class CommonFeatureDiagnostics {
    public enum Stage { CONFIG,DISCOVERY,REGISTERED,MISSING,TRIGGERED,MATCHED,APPLIED,BLOCKED,ERROR,RESTORED,ISOLATED,RECOVERED,OBSERVED,VALIDATED,DEFERRED,AMBIGUOUS,VERIFIED,NOT_TRIGGERED,DISABLED }
    public interface EvidencePort {
        void record(String route,String feature,Stage stage,String detail,long count);
        void append(String message);
        String evidence();
        String journal();
        long dropped();
        void clear();
    }
    private final List<String> flags;
    private final Set<String> policies;
    private final java.util.function.Function<String,List<String>> mapper;
    private final java.util.function.Function<String,String> effectMapper;
    private final EvidencePort port;
    private final String header,master;
    public CommonFeatureDiagnostics(String header,String master,Collection<String> flags,Set<String> policies,
                                    java.util.function.Function<String,List<String>> mapper,java.util.function.Function<String,String> effectMapper,EvidencePort port){
        this.header=clean(header,100);this.master=master;this.flags=Api29.copyList(flags);this.policies=Api29.copySet(policies);this.mapper=mapper;this.effectMapper=effectMapper;this.port=port;
    }
    private List<String> features(String route){List<String> f=mapper.apply(route);return f==null?Api29.list():f;}
    public static String clean(String value,int max){if(value==null)return "";return value.substring(0,Math.min(value.length(),max)).replace('\r',' ').replace('\n',' ').replace('\t',' ');}

    static final int ROUTE_LIMIT=256;
    private static final class RouteState{
        String phase="DECLARED",contract="",reason="";
        long calls,finished,errors,changes,isolated,totalNs,maxNs,samples,registered;
        long last;
    }
    private final LinkedHashMap<String,RouteState> routes=new LinkedHashMap<>();
    private final LinkedHashMap<String,Long> effects=new LinkedHashMap<>();
    private long dropped,started=System.currentTimeMillis();
    private String session=UUID.randomUUID().toString(),lastCallback="none";
    private RouteState route(String id){
        RouteState r=routes.get(id);if(r!=null)return r;
        if(routes.size()>=ROUTE_LIMIT){dropped++;return null;}
        r=new RouteState();routes.put(id,r);return r;
    }
    private void note(String id,Stage stage,String detail,long count){
        List<String> features=features(id);
        if(features.isEmpty())port.record(id,"internal",stage,detail,count);
        else for(String feature:features)port.record(id,feature,stage,detail,count);
    }
    public synchronized void declared(String id,String contract){
        RouteState r=route(id);if(r==null)return;r.contract=clean(contract,500);
        r.phase="DISCOVERY";note(id,Stage.DISCOVERY,"declared",1);
    }
    public synchronized void registered(String id,String contract,boolean repair){
        RouteState r=route(id);if(r==null)return;r.registered++;r.phase=repair?"REPAIRED_REGISTERED":"REGISTERED";r.contract=clean(contract,500);r.reason="";
        note(id,repair?Stage.RECOVERED:Stage.REGISTERED,"physical registration",1);port.append(id+" "+r.phase);
    }
    public static String reason(Throwable t){
        Throwable cause=t;for(int i=0;i<5&&cause.getCause()!=null&&cause.getCause()!=cause;i++)cause=cause.getCause();
        String detail=cause.getClass().getSimpleName();
        // Only resolution exceptions emitted by module code may include candidate count.
        if(cause instanceof NoSuchMethodException){
            String m=cause.getMessage();if(m!=null&&m.matches("[A-Za-z0-9_.$ :#(),;=\\[\\]-]{1,240}"))detail+=" "+m;
        }
        return detail;
    }
    public synchronized void missing(String id,Throwable t){
        RouteState r=route(id);if(r==null)return;r.phase="MISSING";r.reason=reason(t);note(id,Stage.MISSING,r.reason,1);port.append(id+" MISSING "+r.reason);
    }
    public synchronized void begin(String id){RouteState r=route(id);if(r==null)return;r.calls++;r.last=System.currentTimeMillis();lastCallback=id+" begin "+r.last;}
    public synchronized void finish(String id,long nanos,boolean change,boolean timed){
        RouteState r=route(id);if(r==null)return;r.finished++;if(change)r.changes++;
        if(timed){r.samples++;r.totalNs+=Math.max(0,nanos);r.maxNs=Math.max(r.maxNs,nanos);}
        lastCallback=id+" finished "+System.currentTimeMillis();
        if(change&&features(id).size()==1)effect(features(id).get(0),"return/argument change",1);
    }
    public synchronized void error(String id,Throwable e,boolean isolated){
        RouteState r=route(id);if(r==null)return;r.errors++;r.reason=reason(e);
        if(isolated){r.isolated++;r.phase="ISOLATED";}
        note(id,isolated?Stage.ISOLATED:Stage.ERROR,r.reason,1);port.append(id+" "+r.phase+" "+r.reason);
    }
    public synchronized void repair(String message){port.append("repair "+message);}
    public synchronized void syncRegistry(List<HookRepairEngine.Snapshot> snapshots){
        for(var snapshot:snapshots){
            RouteState r=routes.get(snapshot.key());if(r==null)continue;
            // A registered route may already have failed or been released since last callback.
            switch(snapshot.phase()){
                case ISOLATED,REPAIR_QUEUED,REPAIRING,SCHEDULE_FAILED,RELEASE_FAILED,REPAIR_FAILED,INSTALL_FAILED,RELEASED -> r.phase=snapshot.phase().name();
                default -> { }
            }
        }
    }
    public synchronized void effect(String key,String detail,long count){
        if(count<=0)return;effects.merge(key,count,Long::sum);port.record("effect",key,Stage.APPLIED,detail,count);
    }
    public synchronized void observe(String key,String detail,long count){
        if(count<=0)return;port.record("observation",key,Stage.MATCHED,detail,count);
    }
    public synchronized void event(String id,String detail,int count){
        if(count==1||count%100==0||id.endsWith("error"))port.append(id+" "+clean(detail,160)+" count="+count);
        String feature=effectMapper.apply(id);
        if(feature!=null)effect(feature,"explicit module operation "+id,1);
        if(id.endsWith("error"))note(id,Stage.ERROR,clean(detail,100),1);
    }
    public synchronized void clear(){
        // Preserve known route bindings; discard all per-test runtime evidence.
        port.clear();effects.clear();dropped=0;started=System.currentTimeMillis();session=UUID.randomUUID().toString();lastCallback="none";
        for(RouteState r:routes.values()){r.calls=0;r.finished=0;r.errors=0;r.changes=0;r.totalNs=0;r.maxNs=0;r.samples=0;r.last=0;}
    }
    public synchronized String report(Predicate<String> flag,String epoch,String registry,String dispatch){
        StringBuilder out=new StringBuilder(header+"\nepoch="+epoch+"\nsession="+session+"\nstarted="+started+"\ncheckpoint="+System.currentTimeMillis()+"\nlast_callback="+lastCallback+"\n");
        out.append("Note: module changes are not proof of visible effect; route callbacks and host actions differ. Timing excludes original host method.\n[features]\n");
        for(String key:flags){
            long registered=0,missing=0,hits=0,errors=0,isolated=0;
            for(var e:routes.entrySet())if(features(e.getKey()).contains(key)){
                RouteState r=e.getValue();
                if(r.registered>0&&Api29.set("REGISTERED","REPAIRED_REGISTERED","ISOLATED","REPAIR_QUEUED","REPAIRING").contains(r.phase))registered++;
                if(Api29.set("MISSING","INSTALL_FAILED","REPAIR_FAILED","RELEASE_FAILED","SCHEDULE_FAILED","RELEASED").contains(r.phase))missing++;
                hits+=r.calls;errors+=r.errors;
                if(Api29.set("ISOLATED","REPAIR_QUEUED","REPAIRING","RELEASE_FAILED","REPAIR_FAILED","SCHEDULE_FAILED").contains(r.phase))isolated++;
            }
            long evidence=effects.getOrDefault(key,0L);
            out.append(key).append('\t').append(state(flag.test(key),flag.test(master),policies.contains(key),registered,missing,hits,evidence,errors,isolated))
            .append("\tregistered=").append(registered).append("\tmissing=").append(missing).append("\tcallbacks=").append(hits).append("\tchange_evidence=").append(evidence).append("\terrors=").append(errors).append("\tisolated=").append(isolated).append('\n');
        }
        out.append("[routes]\n");
        for(var e:routes.entrySet()){
            RouteState r=e.getValue();out.append(e.getKey()).append('\t').append(r.phase).append("\tcalls=").append(r.calls).append("\tcompleted=").append(r.finished)
            .append("\tchanges=").append(r.changes).append("\terrors=").append(r.errors).append("\ttiming_samples=").append(r.samples)
            .append("\tavg_us=").append(r.samples==0?0:r.totalNs/r.samples/1000).append("\tmax_us=").append(r.maxNs/1000)
            .append("\tlast=").append(r.last).append("\tcontract=").append(r.contract).append("\treason=").append(r.reason).append('\n');
        }
        out.append("[evidence]\n");
        out.append(port.evidence());
        out.append("dropped_routes=").append(dropped).append(" dropped_evidence=").append(port.dropped()).append("\n[repair_registry]\n").append(registry).append(dispatch);
        out.append("\n[journal]\n").append(port.journal()).append('\n');return out.toString();
    }
    public static String state(boolean config,boolean master,boolean policy,long registered,long missing,long hits,long evidence,long errors,long isolated){
        if(!config)return "DISABLED";
        if(policy)return "POLICY_ENABLED";
        if(!master)return "MASTER_DISABLED";
        if(isolated>0&&registered<=isolated)return "ISOLATED";
        if(errors>0&&evidence==0)return "ERROR_NO_CHANGE_EVIDENCE";
        if(evidence>0)return "MODULE_CHANGE_RECORDED";
        if(hits>0)return "TRIGGERED_NO_CHANGE_EVIDENCE";
        if(registered>0)return "REGISTERED_NOT_TRIGGERED";
        if(missing>0)return "UNMATCHED_OR_REGISTRATION_FAILED";
        return "NOT_REGISTERED_OR_DEFERRED";
    }
}
