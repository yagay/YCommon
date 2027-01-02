package com.yagay.hook;

import java.lang.reflect.Executable;
import java.lang.reflect.Method;
import java.util.Objects;

/** Call-scoped, typed mutation draft. No native invocation is exposed. Rules must
 * replace models rather than mutate shared host objects; rollback is shallow. */
public final class HookMutation implements AutoCloseable {
    public enum Phase { BEFORE, AFTER }
    private final Phase phase;
    private final Thread owner=Thread.currentThread();
    private Executable target;
    private Object receiver,result;
    private Object[] args;
    private boolean changed,suppressed;

    private HookMutation(Phase phase,Executable target,Object receiver,Object[] args,Object result){
        this.phase=phase;this.target=Objects.requireNonNull(target);
        this.receiver=receiver;this.args=Objects.requireNonNull(args).clone();this.result=result;
        validateArgs(this.args);
    }
    public static HookMutation before(Executable target,Object receiver,Object[] args){
        return new HookMutation(Phase.BEFORE,target,receiver,args,null);
    }
    public static HookMutation after(Executable target,Object receiver,Object[] args,Object result){
        return new HookMutation(Phase.AFTER,target,receiver,args,result);
    }
    private void check(){if(target==null||Thread.currentThread()!=owner)throw new IllegalStateException("expired/cross-thread mutation");}
    private void beforeOnly(){check();if(phase!=Phase.BEFORE||suppressed)throw new IllegalStateException("before phase unavailable");}
    public Phase phase(){check();return phase;}
    public Executable target(){check();return target;}
    public Object receiver(){check();return receiver;}
    public Object[] args(){check();return args.clone();}
    public boolean argsChanged(){check();return changed;}
    public boolean suppressed(){check();return suppressed;}
    public Object result(){check();if(phase==Phase.BEFORE&&!suppressed)throw new IllegalStateException("result unavailable");return result;}
    public void setArg(int index,Object value){
        beforeOnly();
        if(index<0||index>=args.length)throw new IllegalArgumentException("argument index");
        require(target.getParameterTypes()[index],value);
        args[index]=value;changed=true;
    }
    public void replaceArgs(Object[] values){
        beforeOnly();Object[] copy=Objects.requireNonNull(values).clone();
        validateArgs(copy);args=copy;changed=true;
    }
    public void suppress(Object replacement){
        beforeOnly();validateResult(replacement);suppressed=true;result=replacement;
    }
    public void replaceResult(Object replacement){
        check();if(phase!=Phase.AFTER)throw new IllegalStateException("after phase required");
        validateResult(replacement);result=replacement;
    }
    private void validateArgs(Object[] values){
        Class<?>[] types=target.getParameterTypes();
        if(types.length!=values.length)throw new IllegalArgumentException("argument count");
        for(int i=0;i<types.length;i++)require(types[i],values[i]);
    }
    private void validateResult(Object value){
        if(!(target instanceof Method method))throw new IllegalStateException("constructor result cannot be replaced");
        require(method.getReturnType(),value);
    }
    private static void require(Class<?> type,Object value){
        if(type==void.class){if(value==null)return;}
        else if(!type.isPrimitive()){if(value==null||type.isInstance(value))return;}
        else if((type==boolean.class&&value instanceof Boolean)||(type==byte.class&&value instanceof Byte)
            ||(type==short.class&&value instanceof Short)||(type==char.class&&value instanceof Character)
            ||(type==int.class&&value instanceof Integer)||(type==long.class&&value instanceof Long)
            ||(type==float.class&&value instanceof Float)||(type==double.class&&value instanceof Double))return;
        throw new IllegalArgumentException("incompatible mutation type");
    }
    /** Engine obtains a rollback point before invoking each logical rule. */
    public Runnable rollbackPoint(){
        check();Object[] previous=args.clone();Object oldResult=result;boolean oldChanged=changed,oldSuppressed=suppressed;
        return ()->{check();args=previous.clone();result=oldResult;changed=oldChanged;suppressed=oldSuppressed;};
    }
    @Override public void close(){
        if(Thread.currentThread()!=owner)throw new IllegalStateException("mutation owner thread");
        target=null;receiver=null;args=null;result=null;
    }
}
