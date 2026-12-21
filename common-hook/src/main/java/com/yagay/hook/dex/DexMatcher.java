package com.yagay.hook.dex;

import com.yagay.hook.internal.Api29;

import java.lang.reflect.Method;
import java.util.*;

/** Match independent structural evidence categories; text is supplementary only. */
public final class DexMatcher {
    private DexMatcher() {}
    public enum Feature {
        SIGNATURE(20), OWNER_STRUCTURE(25), OPCODE(30), CALL_GRAPH(35),
        FIELD_ACCESS(25), NUMERIC_CONSTANT(10), TEXT(5);
        final int weight;
        Feature(int weight) { this.weight=weight; }
        boolean structural() { return this!=TEXT && this!=NUMERIC_CONSTANT; }
    }
    public record Candidate(String descriptor, Set<Feature> evidence) {
        public Candidate {
            if (descriptor==null || descriptor.length()>2048 || !descriptor.matches("L[^;]+;->[^()]+\\([^()]*\\).+"))
                throw new IllegalArgumentException("invalid method descriptor");
            evidence=Api29.copySet(evidence);
        }
        public int score() { return evidence.stream().mapToInt(f->f.weight).sum(); }
    }
    public record Policy(Set<Feature> required,int minScore,int margin) {
        public Policy {
            required=Api29.copySet(required);
            if(minScore<1 || margin<1 || required.stream().filter(Feature::structural).count()<2)
                throw new IllegalArgumentException("require two independent structural categories");
        }
    }
    public record Match(Candidate candidate,int candidates,String outcome) {}
    public static Match select(List<Candidate> candidates,Policy policy) {
        return selectValidated(candidates,policy,descriptor->true);
    }
    public static Match selectValidated(List<Candidate> candidates,Policy policy,java.util.function.Predicate<String> valid){
        Set<String> unique=new HashSet<>();
        for(Candidate c:candidates)if(!unique.add(c.descriptor()))return new Match(null,candidates.size(),"AMBIGUOUS_DUPLICATE");
        Candidate best=null,second=null;int bestScore=-1,secondScore=-1;
        for(Candidate c:candidates){
            int score=c.score();
            if(!c.evidence().containsAll(policy.required())||score<policy.minScore()||!valid.test(c.descriptor()))continue;
            if(score>bestScore){second=best;secondScore=bestScore;best=c;bestScore=score;}
            else if(score>secondScore){second=c;secondScore=score;}
        }
        if(best==null)return new Match(null,candidates.size(),"NO_MATCH");
        if(second!=null&&bestScore-secondScore<policy.margin())return new Match(null,candidates.size(),"AMBIGUOUS");
        return new Match(best,candidates.size(),"MATCHED");
    }
    public static String descriptor(Method method) {
        StringBuilder b=new StringBuilder(type(method.getDeclaringClass())).append("->")
            .append(method.getName()).append('(');
        for(Class<?> p:method.getParameterTypes())b.append(type(p));
        return b.append(')').append(type(method.getReturnType())).toString();
    }
    private static String type(Class<?> c) {
        if(c.isArray())return c.getName().replace('.','/');
        if(!c.isPrimitive())return "L"+c.getName().replace('.','/')+";";
        return switch(c.getName()) {
            case "void"->"V"; case "boolean"->"Z"; case "byte"->"B"; case "char"->"C";
            case "short"->"S"; case "int"->"I"; case "long"->"J"; case "float"->"F"; case "double"->"D";
            default->throw new IllegalArgumentException("unknown type");
        };
    }
    /** Resolve without initializing the declaring class. Exact descriptor includes return type. */
    public static Method resolve(String descriptor,ClassLoader loader) throws ReflectiveOperationException {
        int end=descriptor.indexOf(";->");
        if(end<2 || descriptor.charAt(0)!='L')throw new NoSuchMethodException("invalid descriptor");
        Class<?> owner=Class.forName(descriptor.substring(1,end).replace('/','.'),false,loader);
        for(Method m:owner.getDeclaredMethods())if(descriptor(m).equals(descriptor))return m;
        throw new NoSuchMethodException("descriptor not found");
    }
}
