package com.connectan.gameturboplus;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.os.Bundle;

/** ホームのアイコンから、アプリを直接ポップアップで開く。 */
public class PopupActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        String s = getIntent().getStringExtra("app");
        ComponentName n = s == null ? null : ComponentName.unflattenFromString(s);
        if (n != null) for (ResolveInfo r : getPackageManager().queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(n.getPackageName()), 0))
            if (r.activityInfo.name.equals(n.getClassName())) {
                Prefs p = new Prefs(this);
                Popup.open(this, n, getIntent().getIntExtra("shape", p.shape()), p.size());
                break;
            }
        finish();
    }
}
