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
    private MediaProjection projection;
    private VirtualDisplay virtualDisplay;
    private ImageReader reader;
    private int captureWidth,captureHeight;
    private boolean screenReceiverRegistered=false;
    private final BroadcastReceiver screenReceiver=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){if(Intent.ACTION_SCREEN_OFF.equals(i.getAction()))stopSelf();}
    };
    private final MediaProjection.Callback projectionCallback=new MediaProjection.Callback(){
        @Override public void onStop(){stopSelf();}
        @Override public void onCapturedContentResize(int width,int height){
            if(width!=captureWidth||height!=captureHeight){notice("屏幕尺寸已变化，请重新启动翻译");stopSelf();}
        }
    };
    private static final int GREEN=0xff006a5e;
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
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent!=null&&"STOP".equals(intent.getAction())){stopSelf();return START_NOT_STICKY;}
        if(running)return START_NOT_STICKY;
        Intent data=intent==null?null:(Build.VERSION.SDK_INT>=33?intent.getParcelableExtra("captureData",Intent.class):intent.getParcelableExtra("captureData"));
        if(data==null||!Settings.canDrawOverlays(this)){stopSelf();return START_NOT_STICKY;}
        try{
            NotificationManager nm=getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel("screen_translate","屏幕翻译",NotificationManager.IMPORTANCE_LOW));
            PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,ScreenService.class).setAction("STOP"),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            PendingIntent open=PendingIntent.getActivity(this,2,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            Notification n=new Notification.Builder(this,"screen_translate").setSmallIcon(android.R.drawable.ic_menu_view).setContentTitle("一键中文 · 屏幕共享中").setContentText("仅在点击翻译时获取画面").setContentIntent(open).setOngoing(true).addAction(new Notification.Action.Builder(null,"停止",stop).build()).build();
            startForeground(21,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            MediaProjectionManager manager=getSystemService(MediaProjectionManager.class);
            projection=manager.getMediaProjection(intent.getIntExtra("resultCode",Activity.RESULT_CANCELED),data);
            if(projection==null)throw new IllegalStateException("No projection");
            projection.registerCallback(projectionCallback,main);
            captureWidth=screenW();captureHeight=screenH();
            virtualDisplay=projection.createVirtualDisplay("Translaator",captureWidth,captureHeight,getResources().getDisplayMetrics().densityDpi,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,null,null,main);
            if(virtualDisplay==null)throw new IllegalStateException("No display");
            showBubble();running=true;
        }catch(RuntimeException e){notice("无法启动屏幕翻译，请重新授权");stopSelf();}
        return START_NOT_STICKY;
    }
    @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);if(running&&(screenW()!=captureWidth||screenH()!=captureHeight)){notice("屏幕方向已变化，请重新启动翻译");stopSelf();}}
    private void showBubble(){
        if(dead||bubble!=null)return;
        bubble=label("译",28,Color.WHITE,GREEN);bubble.setContentDescription("翻译当前屏幕");bubble.setElevation(dp(6));
        bubbleParams=params(dp(64),dp(64),WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
        bubbleParams.x=Math.max(0,screenW()-dp(72));bubbleParams.y=screenH()/2;
        bubble.setOnClickListener(v->{if(overlay!=null||busy){cancel();return;}if(menu!=null)hideMenu();else openMenu();});
        bubble.setOnTouchListener(new View.OnTouchListener(){float x,y;int bx,by;boolean moved;
            public boolean onTouch(View v,android.view.MotionEvent e){switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:x=e.getRawX();y=e.getRawY();bx=bubbleParams.x;by=bubbleParams.y;moved=false;return true;
                case MotionEvent.ACTION_MOVE:float dx=e.getRawX()-x,dy=e.getRawY()-y;if(Math.abs(dx)+Math.abs(dy)>dp(8)){moved=true;hideMenu();bubbleParams.x=Math.max(0,Math.min(screenW()-dp(64),bx+(int)dx));bubbleParams.y=Math.max(dp(30),Math.min(screenH()-dp(88),by+(int)dy));wm.updateViewLayout(bubble,bubbleParams);}return true;
                case MotionEvent.ACTION_UP:if(!moved)v.performClick();else{bubbleParams.x=bubbleParams.x<screenW()/2?dp(8):screenW()-dp(72);wm.updateViewLayout(bubble,bubbleParams);}return true;
                case MotionEvent.ACTION_CANCEL:return true;default:return false;
            }}
        });
        wm.addView(bubble,bubbleParams);
    }
    private void openMenu(){
        if(menu!=null||busy)return;
        menu=new LinearLayout(this);menu.setOrientation(1);menu.setPadding(dp(12),dp(12),dp(12),dp(12));menu.setBackground(MainActivity.shape(Color.WHITE,dp(22)));menu.setElevation(dp(8));
        TextView title=label("翻译成    ×",18,0xff182e2c,Color.WHITE);title.setMinHeight(dp(40));title.setOnClickListener(v->hideMenu());menu.addView(title);
        for(String[] item:new String[][]{{"中文 · 简体","zh"},{"English · 英文","en"}}){TextView b=label(item[0],22,GREEN,0xffdbf5ec);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(74));lp.topMargin=dp(8);menu.addView(b,lp);b.setOnClickListener(v->capture(item[1]));}
        TextView hint=label("自动识别原文语言",13,0xff617570,Color.WHITE);hint.setMinHeight(dp(34));menu.addView(hint);
        int width=Math.min(dp(264),screenW()-dp(84));
        WindowManager.LayoutParams p=params(width,-2,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
        p.x=bubbleParams.x>screenW()/2?Math.max(dp(8),bubbleParams.x-width-dp(6)):Math.min(screenW()-width-dp(8),bubbleParams.x+dp(70));
        p.y=Math.max(dp(35),Math.min(screenH()-dp(300),bubbleParams.y-dp(115)));wm.addView(menu,p);
    }
    private void remove(View v){if(v!=null&&wm!=null)try{wm.removeViewImmediate(v);}catch(IllegalArgumentException ignored){}}
    private void hideMenu(){remove(menu);menu=null;}
    private void clearOverlay(){remove(overlay);overlay=null;}
    private void restoreBubble(){if(bubble!=null){bubble.setVisibility(View.VISIBLE);bubble.setText("译");bubble.setTextSize(28);bubble.setContentDescription("翻译当前屏幕");}}
    private void cancel(){generation++;busy=false;endFrame();hideMenu();clearOverlay();restoreBubble();}
    private boolean blocked(){
        KeyguardManager k=getSystemService(KeyguardManager.class);
        return k!=null&&k.isKeyguardLocked();
    }
    private void endFrame(){
        if(virtualDisplay!=null)try{virtualDisplay.setSurface(null);}catch(RuntimeException ignored){}
        if(reader!=null){reader.setOnImageAvailableListener(null,null);reader.close();reader=null;}
    }
    private void capture(String target){
        hideMenu();clearOverlay();
        if(blocked()||!running||virtualDisplay==null||!Settings.canDrawOverlays(this)){notice("当前无法翻译，请检查屏幕共享");return;}
        if(screenW()!=captureWidth||screenH()!=captureHeight){stopSelf();return;}
        busy=true;int token=++generation;int width=captureWidth,height=captureHeight;
        if(bubble!=null)bubble.setVisibility(View.INVISIBLE);
        main.postDelayed(()->{
            if(dead||generation!=token)return;
            if(blocked()){failure(token,"锁屏时无法翻译");return;}
            try{
                endFrame();
                ImageReader source=ImageReader.newInstance(width,height,PixelFormat.RGBA_8888,2);
                reader=source;
                
                source.setOnImageAvailableListener(r->{
                    if(reader!=source||dead||generation!=token)return;
                    Bitmap bitmap=null;
                    try(Image image=r.acquireLatestImage()){
                        if(image==null)return;
                        if(blocked()){failure(token,"锁屏时无法翻译");return;}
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
                    endFrame();
                    if(dead||generation!=token){bitmap.recycle();return;}
                    final Bitmap captured=bitmap;restoreBubble();bubble.setText("…");bubble.setContentDescription("取消翻译");
                    try{worker.execute(()->process(captured,target,token,width,height));}catch(RejectedExecutionException e){captured.recycle();failure(token,"翻译服务已关闭");}
                },main);
                virtualDisplay.setSurface(source.getSurface());
                main.postDelayed(()->{if(generation==token&&reader==source)failure(token,"无法获取屏幕画面，请重新启动翻译");},4000);
            }catch(RuntimeException e){failure(token,"无法读取画面，请重新授权");}
        },250);
    }
    private static final class Piece{final Rect box;final String text;Piece(Rect b,String t){box=new Rect(b);text=t;}}
    private void process(Bitmap bitmap,String target,int token,int width,int height){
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
                    try{smart=CloudTranslator.translateGPT(originals,target,gateway,CloudTranslator.gptToken(this));}catch(Exception e){cloudFailed=true;}
                }
                if(smart==null&&!key.isEmpty()&&!originals.isEmpty()){
                    try{smart=CloudTranslator.translate(originals,target,key);}catch(Exception e){cloudFailed=true;}
                }
                if(smart!=null)cloudFailed=false;
                for(int i=0;i<originals.size();i++){
                    if(dead||generation!=token)return;
                    String raw=originals.get(i);
                    try{String translated=smart==null?engine.translate(raw,target):smart.get(i);if(!translated.isEmpty()&&!translated.equals(raw))pieces.add(new Piece(bounds.get(i),translated));}catch(Exception e){failures++;}
                }
            }finally{ocr.close();}
        }catch(Exception e){failure(token,"文字识别失败，请重试");return;}finally{bitmap.recycle();}
        final int failed=failures;final boolean offlineFallback=cloudFailed;
        main.post(()->{
            if(dead||generation!=token)return;
            if(screenW()!=width||screenH()!=height||blocked()){cancel();return;}
            busy=false;restoreBubble();
            if(pieces.isEmpty()){notice(failed>0?"翻译未完成，请检查语言模型":"没有需要翻译的文字");return;}
            overlay=new TranslationView(this,pieces,bw,bh);
            WindowManager.LayoutParams p=params(-1,-1,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
            // Read-only review: dismiss before interacting with the underlying app.
            overlay.setContentDescription("翻译预览，点击任意位置恢复原文");
            overlay.setOnClickListener(v->cancel());
            try{wm.addView(overlay,p);}catch(RuntimeException e){cancel();notice("无法显示翻译覆盖层");return;}
            main.postDelayed(()->{if(generation==token&&overlay!=null)cancel();},30000);
            if(bubble!=null){remove(bubble);try{wm.addView(bubble,bubbleParams);}catch(RuntimeException e){stopSelf();return;}bubble.setText("原文");bubble.setTextSize(17);bubble.setContentDescription("恢复原文");}
            notice(offlineFallback?"智能翻译不可用，已切换离线翻译":failed>0?"部分文字未能翻译，点击画面恢复原文":"点击画面或原文按钮恢复原文");
        });
    }
    private void failure(int token,String message){main.post(()->{if(dead||generation!=token)return;busy=false;endFrame();restoreBubble();notice(message);});}
    private void notice(String message){Toast.makeText(this,message,Toast.LENGTH_SHORT).show();}
    private final class TranslationView extends View {
        private final List<Piece> items;private final int width,height;private final Paint bg=new Paint(Paint.ANTI_ALIAS_FLAG);private final TextPaint text=new TextPaint(Paint.ANTI_ALIAS_FLAG);
        TranslationView(Context c,List<Piece> list,int w,int h){super(c);items=list;width=w;height=h;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);bg.setColor(0xfff3fbf8);text.setColor(0xff12332e);text.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));}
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
        endFrame();hideMenu();clearOverlay();remove(bubble);bubble=null;
        if(virtualDisplay!=null){virtualDisplay.release();virtualDisplay=null;}
        if(projection!=null){projection.unregisterCallback(projectionCallback);projection.stop();projection=null;}
        worker.shutdownNow();stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
    }
}
