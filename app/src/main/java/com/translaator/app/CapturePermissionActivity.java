package com.translaator.app;

import android.app.Activity;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.media.projection.MediaProjectionConfig;
import android.os.Build;
import android.os.Bundle;

/** Only opens the Android-owned consent UI; never holds a projection token for reuse. */
public class CapturePermissionActivity extends Activity {
    private int consentId;
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        consentId=getIntent().getIntExtra("consentId",-1);
        if(saved!=null)return;
        if(!ScreenService.running||consentId<0){finish();return;}
        try{
            MediaProjectionManager manager=getSystemService(MediaProjectionManager.class);
            if(manager==null){deliver(RESULT_CANCELED,null);return;}
            Intent request=Build.VERSION.SDK_INT>=34?manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay()):manager.createScreenCaptureIntent();
            startActivityForResult(request,101);
        }catch(RuntimeException e){deliver(RESULT_CANCELED,null);}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==101)deliver(result,data);
    }
    private void deliver(int result,Intent data){
        if(ScreenService.running){
            Intent service=new Intent(this,ScreenService.class).setAction(result==RESULT_OK&&data!=null?ScreenService.ACTION_CONSENT:ScreenService.ACTION_DENIED).putExtra("consentId",consentId).putExtra("resultCode",result);
            if(data!=null)service.putExtra("captureData",data);
            try{startService(service);}catch(RuntimeException ignored){}
        }
        finish();
    }
}
