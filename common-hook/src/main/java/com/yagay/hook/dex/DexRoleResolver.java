package com.yagay.hook.dex;

import java.lang.reflect.Method;
import java.util.*;
import java.util.function.Predicate;
import java.util.function.BiPredicate;

/** Bounded all-or-nothing structural role assignment. No method can satisfy two roles.
 * Relationship predicates must be backed by independent APK evidence, not names alone. */
public final class DexRoleResolver {
    private DexRoleResolver(){}
    public enum Status { MATCHED, MISSING, AMBIGUOUS, OVER_LIMIT }
    public record Role(String id,DexMatcher.Policy policy,List<DexMatcher.Candidate> candidates){
        public Role{
            if(id==null||!id.matches("[A-Za-z0-9_.-]{1,64}"))throw new IllegalArgumentException("role id");
            Objects.requireNonNull(policy);Objects.requireNonNull(candidates);
            if(candidates.size()>10000)throw new IllegalArgumentException("role candidate limit");
            candidates=Collections.unmodifiableList(new ArrayList<>(candidates));
        }
    }
    public static final class Result {
        private final Status status;
        private final Map<String,DexMatcher.Candidate> members;
        private final int explored;
        private Result(Status status,Map<String,DexMatcher.Candidate> members,int explored){
            this.status=status;this.members=immutable(members);this.explored=explored;
        }
        public Status status(){return status;}
        public Map<String,DexMatcher.Candidate> members(){return members;}
        public int explored(){return explored;}
    }
    private static <T> Map<String,T> immutable(Map<String,T> map){
        return Collections.unmodifiableMap(new LinkedHashMap<>(map));
    }
    private record Qualified(String id,List<DexMatcher.Candidate> candidates){}
    public static Result resolve(List<Role> roles,int groupMargin,int maxNodes,Predicate<Map<String,DexMatcher.Candidate>> relationship){
        if(roles==null||roles.size()<2||roles.size()>16||groupMargin<1||maxNodes<1||maxNodes>100000)
            throw new IllegalArgumentException("role search bounds");
        Objects.requireNonNull(relationship);
        Set<String> ids=new HashSet<>();
        List<Qualified> all=new ArrayList<>();
        boolean missing=false,duplicate=false;
        int margin=groupMargin;
        for(Role r:roles){
            if(!ids.add(r.id()))throw new IllegalArgumentException("duplicate role");
            margin=Math.max(margin,r.policy().margin());
            Set<String> seen=new HashSet<>();
            List<DexMatcher.Candidate> qualified=new ArrayList<>();
            for(var c:r.candidates()){
                if(!seen.add(c.descriptor()))duplicate=true;
                if(c.evidence().containsAll(r.policy().required())&&c.score()>=r.policy().minScore())qualified.add(c);
            }
            if(qualified.isEmpty())missing=true;
            all.add(new Qualified(r.id(),qualified));
        }
        if(duplicate)return new Result(Status.AMBIGUOUS,Collections.emptyMap(),0);
        if(missing)return new Result(Status.MISSING,Collections.emptyMap(),0);
        // Narrowest role first to reduce enumeration; nevertheless a partial search
        // cannot authorize a provisional winner, even if it has the highest score.
        all.sort(Comparator.comparingInt(r->r.candidates().size()));
        Search search=new Search(all,maxNodes,relationship);
        search.walk(0,0);
        if(search.overflow)return new Result(Status.OVER_LIMIT,Collections.emptyMap(),search.explored);
        if(search.best==null)return new Result(Status.MISSING,Collections.emptyMap(),search.explored);
        if(search.second>=0&&search.bestScore-search.second<margin)
            return new Result(Status.AMBIGUOUS,Collections.emptyMap(),search.explored);
        Map<String,DexMatcher.Candidate> ordered=new LinkedHashMap<>();
        for(Role r:roles)ordered.put(r.id(),search.best.get(r.id()));
        return new Result(Status.MATCHED,ordered,search.explored);
    }
    private static final class Search {
        final List<Qualified> roles;final int limit;
        final Predicate<Map<String,DexMatcher.Candidate>> valid;
        final Map<String,DexMatcher.Candidate> current=new LinkedHashMap<>();
        final Set<String> used=new HashSet<>();
        Map<String,DexMatcher.Candidate> best;int bestScore=-1,second=-1,explored;boolean overflow;
        Search(List<Qualified> roles,int limit,Predicate<Map<String,DexMatcher.Candidate>> valid){
            this.roles=roles;this.limit=limit;this.valid=valid;
        }
        void walk(int index,int score){
            if(overflow)return;
            if(Thread.currentThread().isInterrupted())throw new java.util.concurrent.CancellationException("role search interrupted");
            if(index==roles.size()){
                Map<String,DexMatcher.Candidate> candidate=immutable(current);
                if(!valid.test(candidate))return;
                if(score>bestScore){second=bestScore;bestScore=score;best=candidate;}
                else if(score>second)second=score;
                return;
            }
            Qualified role=roles.get(index);
            for(var candidate:role.candidates()){
                if(explored==limit){overflow=true;return;}explored++;
                if(!used.add(candidate.descriptor()))continue;
                current.put(role.id(),candidate);
                walk(index+1,score+candidate.score());
                current.remove(role.id());used.remove(candidate.descriptor());
                if(overflow)return;
            }
        }
    }
    /** Resolve only the complete, selected group. Missing classes or rejected
     * runtime contracts never cause fallback to a lower-ranked assignment. */
    public static Map<String,Method> materialize(Result result,ClassLoader loader,
            Predicate<Method> memberValid,Predicate<Map<String,Method>> groupValid)throws ReflectiveOperationException{
        Objects.requireNonNull(memberValid);
        return materializeRoles(result,loader,(id,method)->memberValid.test(method),groupValid);
    }
    public static Map<String,Method> materializeRoles(Result result,ClassLoader loader,
            BiPredicate<String,Method> memberValid,Predicate<Map<String,Method>> groupValid)throws ReflectiveOperationException{
        Objects.requireNonNull(result);Objects.requireNonNull(memberValid);Objects.requireNonNull(groupValid);
        if(result.status()!=Status.MATCHED)throw new NoSuchMethodException("role contract not matched");
        Map<String,Method> methods=new LinkedHashMap<>();
        for(var item:result.members().entrySet()){
            Method method=DexMatcher.resolve(item.getValue().descriptor(),loader);
            if(!memberValid.test(item.getKey(),method))throw new NoSuchMethodException("role runtime validation failed");
            methods.put(item.getKey(),method);
        }
        Map<String,Method> snapshot=immutable(methods);
        if(new HashSet<>(snapshot.values()).size()!=snapshot.size()||!groupValid.test(snapshot))
            throw new NoSuchMethodException("group runtime validation failed");
        return snapshot;
    }
}
