package com.yagay.common.services;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/** Public GitHub release checking on an owner worker. Release page only; no auto download/install. */
public final class YGitHubUpdates {
    private YGitHubUpdates(){}
    public static List<YUpdatePolicy.Release> fetch(String owner,String repository)throws IOException,JSONException{
        if(owner==null||repository==null||!owner.matches("[A-Za-z0-9-]{1,39}")||!repository.matches("[A-Za-z0-9_.-]{1,100}")||repository.equals(".")||repository.equals(".."))throw new IllegalArgumentException("repository");
        String base="https://api.github.com/repos/"+owner+"/"+repository+"/releases?per_page=30";
        var response=new YHttpClient(Collections.singleton("api.github.com"),10000,15000,2*1024*1024)
            .execute(base,"GET",Collections.singletonMap("Accept","application/vnd.github+json"),null);
        if(!response.successful())throw new IOException("release HTTP "+response.status());
        JSONArray rows=new JSONArray(new String(response.body(),StandardCharsets.UTF_8));
        if(rows.length()>30)throw new IOException("release limit");
        List<YUpdatePolicy.Release> releases=new ArrayList<>();
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.getJSONObject(i);if(row.optBoolean("draft"))continue;
            String tag=row.optString("tag_name","");
            YUpdatePolicy.Version version;
            try{version=YUpdatePolicy.Version.parse(tag);}catch(IllegalArgumentException ignored){continue;}
            String notes=row.optString("body","");if(notes.length()>32768)notes=notes.substring(0,32768);
            // GitHub releases don't provide authoritative Android compatibility; report unknown.
            releases.add(new YUpdatePolicy.Release(version,row.optBoolean("prerelease"),null,null,notes,
                "https://github.com/"+owner+"/"+repository+"/releases/tag/"+tag));
        }
        return Collections.unmodifiableList(releases);
    }
}
