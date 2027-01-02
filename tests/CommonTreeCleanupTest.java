package com.yagay.hook;
import java.util.*;
public final class CommonTreeCleanupTest {
    record Node(String key,boolean disposable,boolean protect,List<Node> children){}
    static Node n(String k,boolean disposable,boolean protect,Node... children){return new Node(k,disposable,protect,new ArrayList<>(Arrays.asList(children)));}
    static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
    static final CommonTreeCleanup.Adapter<Node> ADAPTER=new CommonTreeCleanup.Adapter<>(){
        public List<Node> children(Node n){return n.children();}
        public boolean protectedNode(Node n){return n.protect()||n.key()==null;}
        public boolean removable(Node n){return "promo".equals(n.key());}
        public boolean disposableContainer(Node n){return n.disposable();}
        public Node replaceChildren(Node n,List<Node> children){return new Node(n.key(),n.disposable(),n.protect(),children);}
    };
    public static void main(String[] args){
        Node promo=n("promo",false,false), kept=n("normal",false,false), unknown=n(null,false,false,promo),
          protectedNode=n("system",false,true,promo), wrapper=n("wrapper",true,false,promo),
          realContainer=n("content",false,false,promo);
        Node root=n("root",false,false,wrapper,kept,unknown,protectedNode,realContainer);
        var result=CommonTreeCleanup.plan(root,ADAPTER,100,8);
        check(result.status()==CommonTreeCleanup.Status.INVALID_TREE&&result.root()==root,"shared object must reject whole tree");
        root=n("root",false,false,wrapper,kept,n(null,false,false,n("promo",false,false)),protectedNode=n("system",false,true,n("promo",false,false)),realContainer=n("content",false,false,n("promo",false,false)));
        result=CommonTreeCleanup.plan(root,ADAPTER,100,8);
        check(result.status()==CommonTreeCleanup.Status.CHANGED&&result.removed()==3,"remove only promo + verified emptied disposable wrapper");
        check(result.root().children().size()==4&&result.root().children().get(0)==kept,"retain normal and original identities");
        check(result.root().children().get(1).children().size()==1&&result.root().children().get(2)==protectedNode,"unknown/protected subtrees preserved");
        check(result.root().children().get(3).children().isEmpty(),"do not remove non-disposable container");
        check(root.children().size()==5&&wrapper.children().size()==1,"source graph must not change");
        var overflow=CommonTreeCleanup.plan(root,ADAPTER,2,8);
        check(overflow.status()==CommonTreeCleanup.Status.OVER_LIMIT&&overflow.root()==root,"limit rejects all changes");
        var cycle=n("cycle",false,false);cycle.children().add(cycle);
        check(CommonTreeCleanup.plan(cycle,ADAPTER,100,8).status()==CommonTreeCleanup.Status.INVALID_TREE,"cycle must not produce a partial change");
        var emptyRoot=n("root",false,false,n("promo",false,false));
        check(CommonTreeCleanup.plan(emptyRoot,ADAPTER,100,8).status()==CommonTreeCleanup.Status.EMPTY_GUARD,"reject an empty root");
        Node protectedTarget=n("promo",false,false,n("system",false,true));
        var guarded=CommonTreeCleanup.plan(n("root",false,false,protectedTarget,kept),ADAPTER,100,8);
        check(guarded.status()==CommonTreeCleanup.Status.UNCHANGED,"a parent match cannot remove protected descendants");
        var badAdapter=new CommonTreeCleanup.Adapter<Node>(){
            public List<Node> children(Node n){return n.children();}
            public boolean protectedNode(Node n){return ADAPTER.protectedNode(n);}
            public boolean removable(Node n){return ADAPTER.removable(n);}
            public boolean disposableContainer(Node n){return ADAPTER.disposableContainer(n);}
            public Node replaceChildren(Node n,List<Node> children){return n;}
        };
        check(CommonTreeCleanup.plan(root,badAdapter,100,8).status()==CommonTreeCleanup.Status.ADAPTER_REJECTED,"invalid replacement is not a successful plan");
        System.out.println("CommonTreeCleanupTest passed");
    }
}
