package com.translaator.app;
import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.content.pm.ServiceInfo;
import android.hardware.display.*;
import android.media.*;
import android.media.projection.*;
import android.provider.Settings;
import java.nio.ByteBuffer;
import android.app.KeyguardManager;
import android.content.Context;
import android.graphics.*;

import android.os.*;
import android.text.*;
import android.view.*;

import android.widget.*;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.*;
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions;
import java.util.*;
import java.util.concurrent.*;

public class ScreenService extends Service {
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private WindowManager wm;
    private TextView bubble;
    private LinearLayout menu;
    private View overlay;
    private WindowManager.LayoutParams bubbleParams;
    private volatile int generation=0;
    private boolean busy=false; private volatile boolean dead=false;
    public static volatile boolean running=false;
    static final String ACTION_ENABLE="ENABLE", ACTION_STOP_SHARE="STOP_SHARE", ACTION_CONSENT="CONSENT", ACTION_DENIED="DENIED";
    private boolean awaitingConsent=false;
    // True only while the first post-consent choice is displayed.
    private boolean firstChoice=false;
    private int consentId=0;
    private MediaProjection.Callback projectionCallback;
    private MediaProjection projection;
    private VirtualDisplay virtualDisplay;
    private ImageReader reader;
    private int captureWidth,captureHeight;
    private boolean screenReceiverRegistered=false;
    private final BroadcastReceiver screenReceiver=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){if(Intent.ACTION_SCREEN_OFF.equals(i.getAction())){cancel();}}
    };
    private static final int GREEN=0xff244c32, INK=0xff17251c, AMBER=0xffe8be70, SLEEP=0xffe0e5d8, PAPER=0xfffff9ed, PALE=0xffdce8d4;
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private WindowManager.LayoutParams params(int w,int h,int flags){
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(w,h,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,flags,PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.TOP|Gravity.LEFT;p.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;return p;
    }
    private int screenW(){return wm.getMaximumWindowMetrics().getBounds().width();}
    private int screenH(){return wm.getCurrentWindowMetrics().getBounds().height();}
    private TextView label(String s,int size,int color,int bg){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setTypeface(null,Typeface.BOLD);t.setGravity(Gravity.CENTER);t.setBackground(MainActivity.shape(bg,dp(18)));return t;
    }
    @Override public IBinder onBind(Intent i){return null;}
    @Override public void onCreate(){
        super.onCreate();
        wm=getSystemService(WindowManager.class);
        IntentFilter filter=new IntentFilter(Intent.ACTION_SCREEN_OFF);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(screenReceiver,filter,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(screenReceiver,filter);
        screenReceiverRegistered=true;
    }
    private Notification notification(boolean sharing){
        NotificationManager nm=getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("screen_translate","屏幕翻译",NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,ScreenService.class).setAction(ACTION_STOP_SHARE),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent open=PendingIntent.getActivity(this,2,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this,"screen_translate").setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle(sharing?"一键中文 · 正在共享屏幕":"一键中文 · 悬浮待命")
            .setContentText(sharing?"按需翻译 · 点击停止共享结束会话":"点击悬浮按钮后才请求共享")
            .setContentIntent(open).setOngoing(true).addAction(new Notification.Action.Builder(null,"停止共享",stop).build()).build();
    }
    private void foreground(boolean sharing){
        int type=Build.VERSION.SDK_INT>=34?ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE:ServiceInfo.FOREGROUND_SERVICE_TYPE_NONE;
        if(sharing)type|=ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION;
        startForeground(21,notification(sharing),type);
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        String action=intent==null?null:intent.getAction();
        if("STOP".equals(action)){stopSelf();return START_NOT_STICKY;}
        if(!running){
            if(!ACTION_ENABLE.equals(action)||!Settings.canDrawOverlays(this)){stopSelf();return START_NOT_STICKY;}
            try{foreground(false);showBubble();running=true;}catch(RuntimeException e){notice("无法开启悬浮按钮，请重试");stopSelf();}
            return START_NOT_STICKY;
        }
        if(ACTION_STOP_SHARE.equals(action)){stopSharing();return START_NOT_STICKY;}
        if(ACTION_DENIED.equals(action)||ACTION_CONSENT.equals(action)){
            if(!awaitingConsent||intent.getIntExtra("consentId",-1)!=consentId)return START_NOT_STICKY;
            awaitingConsent=false;
            if(ACTION_DENIED.equals(action)){restoreBubble();notice("已取消共享，可再次翻译");return START_NOT_STICKY;}
            Intent data=Build.VERSION.SDK_INT>=33?intent.getParcelableExtra("captureData",Intent.class):intent.getParcelableExtra("captureData");
            if(data==null||blocked()||!Settings.canDrawOverlays(this)){restoreBubble();return START_NOT_STICKY;}
            beginProjection(intent.getIntExtra("resultCode",Activity.RESULT_CANCELED),data);
        }
        return START_NOT_STICKY;
    }
    private void requestConsent(){
        if(!running||dead||awaitingConsent||busy||blocked()||!Settings.canDrawOverlays(this))return;
        hideMenu();awaitingConsent=true;int id=++consentId;
        bubble.setText("OFF");bubble.setBackground(MainActivity.shape(SLEEP,dp(41)));bubble.setContentDescription("等待屏幕共享授权");
        try{startActivity(new Intent(this,CapturePermissionActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("consentId",id));}
        catch(RuntimeException e){awaitingConsent=false;restoreBubble();notice("无法打开共享授权，请打开应用后重试");}
    }
    private void beginProjection(int result,Intent data){
        try{
            foreground(true);
            MediaProjectionManager manager=getSystemService(MediaProjectionManager.class);
            final MediaProjection active=manager.getMediaProjection(result,data);
            if(active==null)throw new IllegalStateException("No projection");
            projection=active;
            projectionCallback=new MediaProjection.Callback(){
                @Override public void onStop(){if(projection==active){cancel();notice("屏幕共享已停止，悬浮按钮仍在");}}
                @Override public void onCapturedContentResize(int w,int h){if(projection==active&&(w!=captureWidth||h!=captureHeight)){cancel();notice("屏幕尺寸已变化，请重新翻译");}}
            };
            active.registerCallback(projectionCallback,main);
            captureWidth=screenW();captureHeight=screenH();
            virtualDisplay=active.createVirtualDisplay("Translaator",captureWidth,captureHeight,getResources().getDisplayMetrics().densityDpi,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,null,null,main);
            if(virtualDisplay==null)throw new IllegalStateException("No display");
            // Screen 05: consent activates sharing, NOT OCR or translation.
            // Leave the display without an image surface until the user chooses 翻译.
            firstChoice=true;
            restoreBubble();
            openMenu();
        }catch(RuntimeException e){cancel();notice("无法开启屏幕共享，请重新授权");}
    }
    private void releaseProjection(){
        endFrame();
        if(virtualDisplay!=null){virtualDisplay.release();virtualDisplay=null;}
        MediaProjection old=projection;MediaProjection.Callback callback=projectionCallback;projection=null;projectionCallback=null;
        if(old!=null){if(callback!=null)old.unregisterCallback(callback);try{old.stop();}catch(RuntimeException ignored){}}
        if(running&&!dead)try{foreground(false);}catch(RuntimeException ignored){}
    }
    private void stopSharing(){
        if(awaitingConsent||projection!=null){cancel();}
        else {firstChoice=false;hideMenu();restoreBubble();}
        notice("屏幕共享已关闭，悬浮按钮仍在");
    }
    @Override public void onConfigurationChanged(Configuration c){
        super.onConfigurationChanged(c);if(!running)return;cancel();
        if(bubble!=null){bubbleParams.x=Math.max(0,Math.min(screenW()-dp(82),bubbleParams.x));bubbleParams.y=Math.max(dp(30),Math.min(screenH()-dp(106),bubbleParams.y));try{wm.updateViewLayout(bubble,bubbleParams);}catch(RuntimeException ignored){}}
    }
    private void showBubble(){
        if(dead||bubble!=null)return;
        bubble=label("OFF",24,INK,SLEEP);bubble.setBackground(MainActivity.shape(SLEEP,dp(41)));bubble.setContentDescription("悬浮待命，点击请求屏幕共享");bubble.setElevation(dp(4));
        bubbleParams=params(dp(82),dp(82),WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
        bubbleParams.x=Math.max(0,screenW()-dp(90));bubbleParams.y=screenH()/2;
        bubble.setOnClickListener(v->{
            if(awaitingConsent)return;
            if(overlay!=null){restoreOriginal();return;}
            if(projection==null){if(!busy)requestConsent();return;}
            if(firstChoice&&!busy){capture();return;}
            if(menu!=null){dismissChoice();return;}
            openMenu();
        });
        bubble.setOnLongClickListener(v->{if(!awaitingConsent){if(menu!=null)dismissChoice();else if(projection!=null)openMenu();else if(!busy)requestConsent();}return true;});
        bubble.setOnTouchListener(new View.OnTouchListener(){float x,y;int bx,by;boolean moved,held;final Runnable longPress=()->{held=true;if(bubble!=null)bubble.performLongClick();};
            public boolean onTouch(View v,android.view.MotionEvent e){switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:x=e.getRawX();y=e.getRawY();bx=bubbleParams.x;by=bubbleParams.y;moved=false;held=false;main.postDelayed(longPress,600);return true;
                case MotionEvent.ACTION_MOVE:float dx=e.getRawX()-x,dy=e.getRawY()-y;if(held)return true;if(Math.abs(dx)+Math.abs(dy)>dp(8)){moved=true;main.removeCallbacks(longPress);dismissChoice();bubbleParams.x=Math.max(0,Math.min(screenW()-dp(82),bx+(int)dx));bubbleParams.y=Math.max(dp(30),Math.min(screenH()-dp(106),by+(int)dy));wm.updateViewLayout(bubble,bubbleParams);}return true;
                case MotionEvent.ACTION_UP:main.removeCallbacks(longPress);if(held)return true;if(!moved)v.performClick();else{bubbleParams.x=bubbleParams.x<screenW()/2?dp(8):screenW()-dp(90);wm.updateViewLayout(bubble,bubbleParams);}return true;
                case MotionEvent.ACTION_CANCEL:main.removeCallbacks(longPress);return true;default:return false;
            }}
        });
        wm.addView(bubble,bubbleParams);
    }
    private void openMenu(){
        if(menu!=null||awaitingConsent||projection==null||dead)return;
        final boolean initial=firstChoice;
        menu=new LinearLayout(this);menu.setOrientation(LinearLayout.VERTICAL);
        menu.setPadding(dp(16),dp(16),dp(16),dp(16));
        android.graphics.drawable.GradientDrawable panel=MainActivity.shape(PAPER,dp(16));
        panel.setStroke(dp(1),0xffbfc7b8);menu.setBackground(panel);menu.setElevation(dp(8));
        LinearLayout heading=new LinearLayout(this);heading.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=label("屏幕共享中",24,INK,PAPER);title.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        heading.addView(title,new LinearLayout.LayoutParams(0,dp(52),1));
        TextView close=label("×",26,INK,PAPER);close.setContentDescription("关闭菜单");close.setFocusable(true);
        close.setOnClickListener(v->dismissChoice());heading.addView(close,new LinearLayout.LayoutParams(dp(48),dp(52)));menu.addView(heading);
        if(!initial){
            TextView info=label("共享已开启 · 按需翻译为简体中文",17,INK,PALE);
            info.setPadding(dp(10),dp(10),dp(10),dp(10));info.setMinHeight(dp(64));
            LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(-1,-2);ip.topMargin=dp(10);menu.addView(info,ip);
        }
        TextView next=label(initial?"翻译":"继续翻译",22,Color.WHITE,GREEN);
        next.setBackground(MainActivity.shape(GREEN,dp(12)));
        LinearLayout.LayoutParams nextLp=new LinearLayout.LayoutParams(-1,dp(64));nextLp.topMargin=dp(10);menu.addView(next,nextLp);
        next.setEnabled(!busy);next.setAlpha(busy?0.55f:1f);next.setFocusable(true);
        next.setOnClickListener(v->{if(projection!=null&&!busy)capture();});
        TextView stop=label("停止共享",22,INK,SLEEP);
        android.graphics.drawable.GradientDrawable stopBg=MainActivity.shape(SLEEP,dp(12));stopBg.setStroke(dp(1),0xffbfc7b8);stop.setBackground(stopBg);
        LinearLayout.LayoutParams stopLp=new LinearLayout.LayoutParams(-1,dp(64));stopLp.topMargin=dp(10);menu.addView(stop,stopLp);stop.setOnClickListener(v->stopSharing());stop.setFocusable(true);
        TextView hint=label(initial?"尚未翻译，请选择操作。":"恢复原文不会停止共享。",17,INK,PAPER);
        hint.setTypeface(null,Typeface.NORMAL);hint.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);hint.setMinHeight(dp(36));
        LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-1,-2);hp.topMargin=dp(10);menu.addView(hint,hp);
        int width=Math.min(dp(320),screenW()-dp(24));
        WindowManager.LayoutParams p=params(width,-2,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
        p.x=Math.max(dp(8),(screenW()-width)/2);
        p.y=Math.max(dp(35),Math.min(dp(132),screenH()-dp(initial?285:365)));
        try{wm.addView(menu,p);}catch(RuntimeException e){menu=null;notice("无法显示操作菜单，请再次点击悬浮按钮");}
    }
    // Closing the first menu leaves the sharing session active, like Screen 08.
    private void dismissChoice(){hideMenu();if(firstChoice){firstChoice=false;restoreBubble();}}
    private void remove(View v){if(v!=null&&wm!=null)try{wm.removeViewImmediate(v);}catch(IllegalArgumentException ignored){}}
    private void hideMenu(){remove(menu);menu=null;}
    private void clearOverlay(){remove(overlay);overlay=null;}
    private void restoreBubble(){
        if(bubble==null)return;
        boolean active=projection!=null;
        bubble.setVisibility(View.VISIBLE);bubble.setText(active?(firstChoice?"翻译":"共享中"):"OFF");bubble.setTextSize(active&&!firstChoice?19:24);bubble.setTextColor(INK);
        bubble.setBackground(MainActivity.shape(active?AMBER:SLEEP,dp(41)));
        bubble.setContentDescription(active?(firstChoice?"屏幕共享已开启，点击翻译":"屏幕共享中，点击继续翻译或停止共享"):"悬浮待命，点击请求屏幕共享");
    }
    private void restoreOriginal(){generation++;busy=false;firstChoice=false;endFrame();hideMenu();clearOverlay();restoreBubble();}
    private void cancel(){generation++;consentId++;awaitingConsent=false;firstChoice=false;busy=false;releaseProjection();hideMenu();clearOverlay();restoreBubble();}
    private boolean blocked(){
        KeyguardManager k=getSystemService(KeyguardManager.class);
        return k!=null&&k.isKeyguardLocked();
    }
    private void endFrame(){
        if(virtualDisplay!=null)try{virtualDisplay.setSurface(null);}catch(RuntimeException ignored){}
        if(reader!=null){reader.setOnImageAvailableListener(null,null);reader.close();reader=null;}
    }
    private void capture(){
        if(busy||awaitingConsent)return;
        firstChoice=false;hideMenu();clearOverlay();
        if(blocked()||!running||virtualDisplay==null||!Settings.canDrawOverlays(this)){cancel();notice("当前无法翻译，请重新授权");return;}
        if(screenW()!=captureWidth||screenH()!=captureHeight){cancel();return;}
        busy=true;int token=++generation;int width=captureWidth,height=captureHeight;
        if(bubble!=null)bubble.setVisibility(View.INVISIBLE);
        main.postDelayed(()->{
            if(dead||generation!=token)return;
            if(blocked()){cancel();notice("锁屏时无法翻译");return;}
            try{
                endFrame();
                ImageReader source=ImageReader.newInstance(width,height,PixelFormat.RGBA_8888,2);
                reader=source;
                
                source.setOnImageAvailableListener(r->{
                    if(reader!=source||dead||generation!=token)return;
                    Bitmap bitmap=null;
                    try(Image image=r.acquireLatestImage()){
                        if(image==null)return;
                        if(blocked()){cancel();notice("锁屏时无法翻译");return;}
                        Image.Plane plane=image.getPlanes()[0];
                        ByteBuffer buffer=plane.getBuffer();
                        int stride=plane.getRowStride(),pixel=plane.getPixelStride();
                        int padded=stride/pixel;
                        Bitmap full=Bitmap.createBitmap(padded,height,Bitmap.Config.ARGB_8888);
                        try{
                            // The final row may omit trailing padding; copy only valid pixels.
                            if(buffer.remaining()>=full.getByteCount())full.copyPixelsFromBuffer(buffer);
                            else {
                                ByteBuffer packed=ByteBuffer.allocateDirect(padded*height*4);
                                packed.put(buffer);packed.rewind();full.copyPixelsFromBuffer(packed);
                            }
                            bitmap=Bitmap.createBitmap(full,0,0,width,height);
                        }finally{if(bitmap!=full)full.recycle();}
                    }catch(RuntimeException e){failure(token,"无法读取画面");return;}
                    if(bitmap==null)return;
                    endFrame(); // Detach the frame surface, retain the user-approved sharing session.
                    if(dead||generation!=token){bitmap.recycle();return;}
                    final Bitmap captured=bitmap;restoreBubble();bubble.setText("翻译中");bubble.setTextSize(19);bubble.setBackground(MainActivity.shape(PALE,dp(41)));bubble.setContentDescription("正在翻译");
                    try{worker.execute(()->process(captured,token,width,height));}catch(RejectedExecutionException e){captured.recycle();failure(token,"翻译服务已关闭");}
                },main);
                virtualDisplay.setSurface(source.getSurface());
                main.postDelayed(()->{if(generation==token&&reader==source)failure(token,"无法获取屏幕画面，请重新启动翻译");},4000);
            }catch(RuntimeException e){failure(token,"无法读取画面，请重新授权");}
        },250);
    }
    private static final class Piece{final Rect box;final String text;Piece(Rect b,String t){box=new Rect(b);text=t;}}
    private void process(Bitmap bitmap,int token,int width,int height){
        List<Piece> pieces=new ArrayList<>();int failures=0;boolean cloudFailed=false;int bw=bitmap.getWidth(),bh=bitmap.getHeight();
        try(Engine engine=new Engine()){
            TextRecognizer ocr=TextRecognition.getClient(new ChineseTextRecognizerOptions.Builder().build());
            try{
                Text result=Tasks.await(ocr.process(InputImage.fromBitmap(bitmap,0)),30,TimeUnit.SECONDS);
                List<Rect> bounds=new ArrayList<>();List<String> originals=new ArrayList<>();
                for(Text.TextBlock block:result.getTextBlocks()){
                    if(dead||generation!=token)return;
                    Rect r=block.getBoundingBox();String raw=block.getText();if(r==null||r.top<dp(28)||r.bottom>bh-dp(24)||raw.trim().isEmpty())continue;
                    bounds.add(r);originals.add(raw);
                }
                List<String> smart=null;String key=CloudTranslator.key(this);
                String gateway=CloudTranslator.gptUrl(this);
                if(!gateway.isEmpty()&&!originals.isEmpty()){
                    try{smart=CloudTranslator.translateGPT(originals,gateway,CloudTranslator.gptToken(this));}catch(Exception e){cloudFailed=true;}
                }
                if(smart==null&&!key.isEmpty()&&!originals.isEmpty()){
                    try{smart=CloudTranslator.translate(originals,key);}catch(Exception e){cloudFailed=true;}
                }
                if(smart!=null)cloudFailed=false;
                for(int i=0;i<originals.size();i++){
                    if(dead||generation!=token)return;
                    String raw=originals.get(i);
                    try{String translated=smart==null?engine.translate(raw):engine.simplify(smart.get(i));if(!translated.isEmpty()&&!translated.equals(raw))pieces.add(new Piece(bounds.get(i),translated));}catch(Exception e){failures++;}
                }
            }finally{ocr.close();}
        }catch(Exception e){failure(token,"文字识别失败，请重试");return;}finally{bitmap.recycle();}
        final int failed=failures;final boolean offlineFallback=cloudFailed;
        main.post(()->{
            if(dead||generation!=token)return;
            if(screenW()!=width||screenH()!=height||blocked()){cancel();return;}
            busy=false;hideMenu();restoreBubble();
            if(pieces.isEmpty()){notice(failed>0?"翻译未完成，请检查语言模型":"没有需要翻译的文字");return;}
            overlay=new TranslationView(this,pieces,bw,bh);
            WindowManager.LayoutParams p=params(-1,-1,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
            // Read-only review: dismiss before interacting with the underlying app.
            overlay.setContentDescription("翻译预览，点击任意位置恢复原文");
            overlay.setOnClickListener(v->restoreOriginal());
            try{wm.addView(overlay,p);}catch(RuntimeException e){cancel();notice("无法显示翻译覆盖层");return;}
            main.postDelayed(()->{if(generation==token&&overlay!=null)restoreOriginal();},30000);
            if(bubble!=null){remove(bubble);try{wm.addView(bubble,bubbleParams);}catch(RuntimeException e){stopSelf();return;}bubble.setText("原文");bubble.setTextSize(24);bubble.setTextColor(Color.WHITE);bubble.setBackground(MainActivity.shape(GREEN,dp(41)));bubble.setContentDescription("恢复原文");}
            notice(offlineFallback?"智能翻译不可用，已切换离线翻译":failed>0?"部分文字未能翻译，点击画面恢复原文":"已翻译为中文，点击原文恢复");
        });
    }
    private void failure(int token,String message){main.post(()->{if(dead||generation!=token)return;busy=false;endFrame();hideMenu();restoreBubble();notice(message);});}
    private void notice(String message){Toast.makeText(this,message,Toast.LENGTH_SHORT).show();}
    private final class TranslationView extends View {
        private final List<Piece> items;private final int width,height;private final Paint bg=new Paint(Paint.ANTI_ALIAS_FLAG);private final TextPaint text=new TextPaint(Paint.ANTI_ALIAS_FLAG);
        TranslationView(Context c,List<Piece> list,int w,int h){super(c);items=list;width=w;height=h;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);bg.setColor(PAPER);text.setColor(INK);text.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));}
        @Override protected void onDraw(Canvas canvas){super.onDraw(canvas);int[] loc=new int[2];getLocationOnScreen(loc);float sx=(float)screenW()/width,sy=(float)screenH()/height;
            for(Piece p:items){
                float left=Math.max(0,p.box.left*sx-loc[0]),top=Math.max(0,p.box.top*sy-loc[1]);
                int w=Math.max(dp(24),Math.min(getWidth()-(int)left,(int)(p.box.width()*sx+dp(8))));if(w<=dp(8))continue;
                float originalH=Math.max(dp(16),p.box.height()*sy);float size=Math.min(dp(22),Math.max(dp(13),originalH*0.72f));
                StaticLayout layout=null;int inner=Math.max(1,w-dp(6));
                while(size>=dp(11)){text.setTextSize(size);layout=StaticLayout.Builder.obtain(p.text,0,p.text.length(),text,inner).setIncludePad(false).build();if(layout.getHeight()<=originalH+dp(8))break;size-=dp(1);}
                if(layout==null)continue;
                float h=Math.max(originalH,layout.getHeight()+dp(4));canvas.drawRoundRect(left,top,Math.min(getWidth(),left+w),Math.min(getHeight(),top+h),dp(3),dp(3),bg);canvas.save();canvas.translate(left+dp(3),top+dp(2));layout.draw(canvas);canvas.restore();
            }
        }
    }
    @Override public void onDestroy(){
        dead=true;running=false;generation++;busy=false;
        if(screenReceiverRegistered){unregisterReceiver(screenReceiver);screenReceiverRegistered=false;}
        releaseProjection();hideMenu();clearOverlay();remove(bubble);bubble=null;
        worker.shutdownNow();stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
    }
}
