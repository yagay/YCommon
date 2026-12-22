package com.yagay.common.sdk.diagnostic;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import com.yagay.common.sdk.YCommon;
import java.io.*;

public final class YAndroidDiagnostics {
    private YAndroidDiagnostics() {}
    /** User chooses a document; no storage permissions or public files required. */
    public static Intent createExportIntent() {
        return new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/zip").putExtra(Intent.EXTRA_TITLE, "YCommon-diagnostic.zip");
    }
    public static void writeExport(Context context, Uri destination, YCommon runtime, YPerformance performance)
        throws IOException {
        writeExport(context,destination,runtime,performance,null);
    }
    public static void writeExport(Context context,Uri destination,YCommon runtime,YPerformance performance,YDiagnosticContributors contributors)throws IOException {
        if (destination == null || !"content".equals(destination.getScheme())) throw new IllegalArgumentException("document URI");
        OutputStream out = context.getContentResolver().openOutputStream(destination, "wt");
        if (out == null) throw new IOException("document unavailable");
        YDiagnosticArchive.write(out, runtime, performance, 3000,contributors,context.getFilesDir().toPath());
    }
}
