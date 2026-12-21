package com.yagay.hook;

import com.yagay.hook.internal.Api29;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.function.Predicate;

/** A bounded, complete group of distinct verified members. No partial acceptance. */
public final class VerifiedGroup {
    private VerifiedGroup(){}
    public static <T> boolean valid(List<T> members,int max,Predicate<T> memberValid,Predicate<List<T>> groupValid){
        if(members==null||max<1||members.isEmpty()||members.size()>max)return false;
        var seen=new HashSet<T>();
        for(T member:members)if(member==null||!seen.add(member)||!memberValid.test(member))return false;
        return groupValid.test(Api29.copyList(members));
    }
    public static <C,T> List<T> materialize(List<C> raw,int max,VerifiedResolution.Materialize<C,T> resolver,
            Predicate<T> memberValid,Predicate<List<T>> groupValid)throws ReflectiveOperationException{
        if(raw==null||max<1||raw.isEmpty()||raw.size()>max)throw new NoSuchMethodException("group candidate count rejected");
        var members=new ArrayList<T>(raw.size());
        for(C candidate:raw){
            if(candidate==null)throw new NoSuchMethodException("null group candidate");
            members.add(resolver.resolve(candidate));
        }
        if(!valid(members,max,memberValid,groupValid))throw new NoSuchMethodException("incomplete, duplicate or invalid group");
        return Api29.copyList(members);
    }
    /** Repair only the same logical member of an unchanged, verified group.
     * Order may differ; membership may not. No remapping to another candidate. */
    public static <T> T sameMember(List<T> original,List<T> fresh,T target,int max,
            Predicate<T> memberValid,Predicate<List<T>> groupValid)throws ReflectiveOperationException{
        if(!valid(original,max,memberValid,groupValid)||!valid(fresh,max,memberValid,groupValid)||
                !new HashSet<>(original).equals(new HashSet<>(fresh))||!original.contains(target))
            throw new NoSuchMethodException("group contract changed");
        for(T member:fresh)if(member.equals(target))return member;
        throw new NoSuchMethodException("group member missing");
    }
}
