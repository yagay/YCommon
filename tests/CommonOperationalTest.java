package com.yagay.hook;
import java.util.*;
import java.io.*;
public final class CommonOperationalTest {
    public static void main(String[] args)throws Exception{
        var head=CommonRootCommand.execute(new String[]{"sh","-c","printf 123456"},2,4,false);
        var tail=CommonRootCommand.execute(new String[]{"sh","-c","printf 123456"},2,4,true);
        if(!head.ok()||!head.truncated()||!head.output().equals("1234")||!tail.output().equals("3456"))throw new AssertionError("bounded output");
        if(CommonRootCommand.execute(new String[]{"sh","-c","exit 7"},2,8,false).exitCode()!=7)throw new AssertionError("exit");
        if(CommonRootCommand.validPackage("com.example;id")||!CommonRootCommand.validPackage("com.example.app"))throw new AssertionError("package");
        String safe=CommonDiagnosticText.redact("Authorization: Bearer abc\npassword=\"hello world\"\nhttps://example.com/a");
        if(safe.contains("abc")||safe.contains("hello")||safe.contains("example.com"))throw new AssertionError("redaction");
        Object root=new Object(),a=new Object(),b=new Object();
        List<Object> children=new ArrayList<>(List.of(a));var index=new ScanLocalIndex<Object,String>(node->node==root?children:List.of(),Object::toString,20);
        if(!index.children(root).equals(List.of(root,a)))throw new AssertionError("scan");
        children.add(b);index.structureChanged(root);
        if(!index.children(root).equals(List.of(root,a,b)))throw new AssertionError("invalidate");
        var indexed=ScanLocalIndex.<Object,String>indexed(node->node==root?children.size():0,(node,i)->children.get(i),Object::toString,1);
        var direct=indexed.direct(root);
        if(direct!=indexed.direct(root))throw new AssertionError("indexed cache reuse");
        if(indexed.walk(root,3,x->true).size()!=3)throw new AssertionError("caller walk limit");
        children.set(0,new Object());
        if(direct==indexed.direct(root))throw new AssertionError("rebind detection");
        System.out.println("CommonOperationalTest passed");
    }
}
