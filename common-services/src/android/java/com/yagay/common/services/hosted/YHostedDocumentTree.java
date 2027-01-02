package com.yagay.common.services.hosted;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.DocumentsContract;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.*;

/** Generic SAF tree operations restricted to user-selected persistent tree grants. */
public final class YHostedDocumentTree {
    public record Item(Uri uri,String name,String mime,long bytes,long modified,int flags){
        public boolean directory(){return DocumentsContract.Document.MIME_TYPE_DIR.equals(mime);}
        public boolean supports(int flag){return (flags&flag)!=0;}
    }
    private final Context app;
    private final Uri tree;
    /** Public factory for app-owned SAF adapters; the caller must already hold a persisted tree grant. */
    public static YHostedDocumentTree open(Context context,Uri tree){return new YHostedDocumentTree(context,tree);}
    YHostedDocumentTree(Context context,Uri tree){
        app=context.getApplicationContext();this.tree=Objects.requireNonNull(tree);
        if(!"content".equals(tree.getScheme())||!DocumentsContract.isTreeUri(tree))throw new IllegalArgumentException("tree URI");
        requireGrant(false);
    }
    private void requireGrant(boolean write){
        for(var grant:app.getContentResolver().getPersistedUriPermissions())
            if(tree.equals(grant.getUri())&&(write?grant.isWritePermission():grant.isReadPermission()))return;
        throw new SecurityException("tree grant unavailable");
    }
    public Uri root(){return DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));}
    private void scoped(Uri uri){
        if(!Objects.equals(uri.getAuthority(),tree.getAuthority())||
           !DocumentsContract.isTreeUri(uri)||!DocumentsContract.getTreeDocumentId(tree).equals(DocumentsContract.getTreeDocumentId(uri)))
            throw new IllegalArgumentException("outside tree");
    }
    public List<Item> list(Uri directory)throws IOException{
        requireGrant(false);scoped(directory);
        var child=DocumentsContract.buildChildDocumentsUriUsingTree(tree,DocumentsContract.getDocumentId(directory));
        String[] columns={DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,DocumentsContract.Document.COLUMN_SIZE,DocumentsContract.Document.COLUMN_LAST_MODIFIED,DocumentsContract.Document.COLUMN_FLAGS};
        List<Item> items=new ArrayList<>();
        try(var c=app.getContentResolver().query(child,columns,null,null,null)){
            if(c==null)throw new IOException("directory unavailable");
            while(c.moveToNext()){
                if(items.size()>=10000)throw new IOException("directory exceeds 10000 entries");
                items.add(new Item(DocumentsContract.buildDocumentUriUsingTree(tree,c.getString(0)),c.getString(1),c.getString(2),
                    c.isNull(3)?-1:c.getLong(3),c.isNull(4)?-1:c.getLong(4),c.getInt(5)));
            }
        }
        items.sort(Comparator.comparing(Item::directory).reversed().thenComparing(Item::name,String.CASE_INSENSITIVE_ORDER));
        return Collections.unmodifiableList(items);
    }
    private static String name(String raw){
        String value=raw==null?"":raw.trim();
        if(value.isEmpty()||value.length()>255||value.contains("/")||value.contains("\\")||value.equals(".")||value.equals(".."))
            throw new IllegalArgumentException("invalid document name");
        return value;
    }
    public Uri createDirectory(Uri parent,String name)throws IOException{
        requireGrant(true);scoped(parent);
        Uri result=DocumentsContract.createDocument(app.getContentResolver(),parent,DocumentsContract.Document.MIME_TYPE_DIR,name(name));
        if(result==null)throw new IOException("create failed");return result;
    }
    public Uri rename(Item item,String name)throws IOException{
        requireGrant(true);scoped(item.uri());
        if(!item.supports(DocumentsContract.Document.FLAG_SUPPORTS_RENAME))throw new IOException("rename unsupported");
        Uri result=DocumentsContract.renameDocument(app.getContentResolver(),item.uri(),name(name));
        if(result==null)throw new IOException("rename failed");return result;
    }
    public void delete(Item item)throws IOException{
        requireGrant(true);scoped(item.uri());
        if(!item.supports(DocumentsContract.Document.FLAG_SUPPORTS_DELETE))throw new IOException("delete unsupported");
        if(!DocumentsContract.deleteDocument(app.getContentResolver(),item.uri()))throw new IOException("delete failed");
    }
    public Intent openIntent(Item item){
        requireGrant(false);scoped(item.uri());
        return new Intent(Intent.ACTION_VIEW).setDataAndType(item.uri(),item.mime()).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    }
    public Uri treeUri(){return tree;}
    public Item stat(Uri document)throws IOException{
        requireGrant(false);scoped(document);
        String[] columns={DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,DocumentsContract.Document.COLUMN_SIZE,DocumentsContract.Document.COLUMN_LAST_MODIFIED,DocumentsContract.Document.COLUMN_FLAGS};
        try(var c=app.getContentResolver().query(document,columns,null,null,null)){
            if(c==null||!c.moveToFirst())throw new IOException("document unavailable");
            return new Item(document,c.getString(1),c.getString(2),c.isNull(3)?-1:c.getLong(3),c.isNull(4)?-1:c.getLong(4),c.getInt(5));
        }
    }
    public InputStream openRead(Uri document)throws IOException{
        requireGrant(false);scoped(document);
        InputStream in=app.getContentResolver().openInputStream(document);
        if(in==null)throw new IOException("read unavailable");
        return in;
    }
    public OutputStream openWrite(Uri document,boolean append)throws IOException{
        requireGrant(true);scoped(document);
        OutputStream out=null;
        try{
            out=app.getContentResolver().openOutputStream(document,append?"wa":"wt");
        }catch(IOException|IllegalArgumentException unsupported){
            if(!append)throw unsupported instanceof IOException?(IOException)unsupported:new IOException("write unavailable",unsupported);
        }
        if(out==null&&append){
            try(InputStream existing=openRead(document)){
                out=app.getContentResolver().openOutputStream(document,"w");
                if(out==null)throw new IOException("write unavailable");
                byte[] buffer=new byte[65536];int n;
                while((n=existing.read(buffer))!=-1)out.write(buffer,0,n);
                return out;
            }
        }
        if(out==null)throw new IOException("write unavailable");
        return out;
    }
    public Uri createFile(Uri parent,String name,String mime)throws IOException{
        requireGrant(true);scoped(parent);
        String type=mime==null||mime.trim().isEmpty()?"application/octet-stream":mime;
        Uri result=DocumentsContract.createDocument(app.getContentResolver(),parent,type,name(name));
        if(result==null)throw new IOException("create failed");return result;
    }
    public Uri copy(Item item,Uri targetParent)throws IOException{
        requireGrant(true);scoped(item.uri());scoped(targetParent);
        if(item.directory()){
            Uri created=createDirectory(targetParent,item.name());
            for(Item child:list(item.uri()))copy(child,created);
            return created;
        }
        try{
            Uri result=DocumentsContract.copyDocument(app.getContentResolver(),item.uri(),targetParent);
            if(result!=null)return result;
        }catch(RuntimeException unsupported){}
        Uri created=createFile(targetParent,item.name(),item.mime());
        try(InputStream in=openRead(item.uri());OutputStream out=openWrite(created,false)){
            byte[] buffer=new byte[65536];int n;
            while((n=in.read(buffer))!=-1)out.write(buffer,0,n);
        }
        return created;
    }
    public Uri move(Item item,Uri targetParent)throws IOException{
        requireGrant(true);scoped(item.uri());scoped(targetParent);
        Uri copied=copy(item,targetParent);
        delete(item);
        return copied;
    }
    public void writeBytes(Uri document,byte[] data)throws IOException{
        try(OutputStream out=openWrite(document,false)){out.write(data);}
    }
    public byte[] readBytes(Uri document,int maxBytes)throws IOException{
        if(maxBytes<=0)throw new IllegalArgumentException("maxBytes");
        try(InputStream in=openRead(document);java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()){
            byte[] buffer=new byte[65536];int n,total=0;
            while((n=in.read(buffer))!=-1){
                total+=n;if(total>maxBytes)throw new IOException("document exceeds limit");
                out.write(buffer,0,n);
            }
            return out.toByteArray();
        }
    }
}
