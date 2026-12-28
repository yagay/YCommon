package com.yagay.common.sdk.diagnostic;

import java.util.*;

/** Shared diagnostic signal classification; returns categories, not personal log content. */
public final class YIssueClassifier {
    private YIssueClassifier(){}
    public static String classify(String line){
        String lower=Objects.requireNonNull(line).toLowerCase(Locale.ROOT);
        if(lower.contains("fatal exception"))return "crash";
        if(lower.contains("fatal signal 11")||lower.contains("sigsegv")||lower.contains("fatal signal 6")||lower.contains("sigabrt"))return "native";
        if(lower.contains("anr in "))return "anr";
        if(lower.contains("outofmemoryerror"))return "memory";
        if(lower.contains("transactiontoolargeexception")||lower.contains("deadobjectexception"))return "binder";
        if(lower.contains("securityexception"))return "permission";
        if(lower.contains("avc: denied"))return "selinux";
        if(lower.contains("renderer process")&&(lower.contains("gone")||lower.contains("crash")))return "webview";
        if(lower.contains("nosuchmethod")||lower.contains("no such method")||lower.contains("classnotfoundexception")||
            lower.contains("hook_failed"))return "hook";
        return null;
    }
    public static Map<String,Integer> summarize(Collection<String> tails){
        Map<String,Integer> counts=new TreeMap<>();
        for(String tail:tails)for(String line:tail.split("\\R")){
            String category=classify(line);if(category!=null)counts.merge(category,1,(a,b)->a==Integer.MAX_VALUE?a:a+b);
        }
        return Collections.unmodifiableMap(counts);
    }
}
