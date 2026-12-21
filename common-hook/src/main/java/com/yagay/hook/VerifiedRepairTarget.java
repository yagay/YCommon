package com.yagay.hook;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;

/** Verify an executable after old registration release. The host's resolver must
 * independently establish role identity and candidate uniqueness. This class
 * verifies ABI compatibility, not business semantics. No heuristic remapping. */
public final class VerifiedRepairTarget {
    private VerifiedRepairTarget(){}
    public static Executable exact(Executable target)throws ReflectiveOperationException {
        if(target==null)throw new NoSuchMethodException("missing target");
        Executable found=target instanceof Method m
            ? m.getDeclaringClass().getDeclaredMethod(m.getName(),m.getParameterTypes())
            : target.getDeclaringClass().getDeclaredConstructor(target.getParameterTypes());
        if(!found.equals(target))throw new NoSuchMethodException("signature changed");
        return found;
    }
    public static Executable replacement(Executable original,Executable selected)throws ReflectiveOperationException {
        if(original==null||selected==null)throw new NoSuchMethodException("missing verified replacement");
        Executable found=exact(selected);
        if(original.equals(found))return found;
        // A caller depending on receiver-specific fields cannot be moved across owners.
        if(!(original instanceof Method prior)||!(found instanceof Method next)
            || prior.getDeclaringClass()!=next.getDeclaringClass()
            || prior.getReturnType()!=next.getReturnType()
            || Modifier.isStatic(prior.getModifiers())!=Modifier.isStatic(next.getModifiers())
            || Modifier.isAbstract(next.getModifiers())||next.isBridge()||next.isSynthetic()
            || !Arrays.equals(prior.getParameterTypes(),next.getParameterTypes()))
            throw new NoSuchMethodException("incompatible verified replacement");
        return found;
    }
}
