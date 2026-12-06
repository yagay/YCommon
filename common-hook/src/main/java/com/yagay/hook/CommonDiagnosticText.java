package com.yagay.hook;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/** Best-effort textual redaction, not an anonymization guarantee. Structured sections require schema validation. */
public final class CommonDiagnosticText {
    private CommonDiagnosticText(){}
    private static final Pattern HEADERS=Pattern.compile("(?im)(\\b(?:authorization|proxy-authorization|cookie|set-cookie)\\s*[:=]\\s*)[^\\r\\n]*");
    private static final Pattern SECRETS=Pattern.compile("(?i)([\\x22']?\\b(?:password|access[_-]?token|refresh[_-]?token|secret|api[_-]?key)[\\x22']?\\s*[:=]\\s*)(?:\\x22[^\\x22\\r\\n]*\\x22|'[^'\\r\\n]*'|[^\\s,;]+)");
    private static final Pattern URL=Pattern.compile("(?i)https?://[^\\s\\x22'<>]+");
    public static String redact(String raw){return URL.matcher(SECRETS.matcher(HEADERS.matcher(raw).replaceAll("$1[REDACTED]")).replaceAll("$1[REDACTED]")).replaceAll("[URL]");}
    public static String fileTail(File file,int cap)throws IOException{
        if(cap<1||cap>2*1024*1024)throw new IllegalArgumentException("invalid tail limit");
        if(!file.isFile())return "";
        try(RandomAccessFile in=new RandomAccessFile(file,"r")){
            long size=in.length();int length=(int)Math.min(size,cap);in.seek(Math.max(0,size-length));
            byte[] data=new byte[length];int n=0;while(n<length){int read=in.read(data,n,length-n);if(read<0)break;n+=read;}
            return new String(data,0,n,StandardCharsets.UTF_8);
        }
    }
}
