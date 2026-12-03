package com.translaator.app;
import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.Context;
import android.graphics.*;
import android.hardware.HardwareBuffer;
import android.os.*;
import android.text.*;
import android.view.*;
import android.view.accessibility.*;
import android.widget.*;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.*;
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions;
import java.util.*;
import java.util.concurrent.*;

public class ScreenService extends AccessibilityService {
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private WindowManager wm;
    private TextView bubble;
    private LinearLayout menu;
    private View overlay;
    private WindowManager.LayoutParams bubbleParams;
    private volatile int generation=0;
    private boolean busy=false; private volatile boolean dead=false;
    private String activePackage="";
    private static final int GREEN=0xff006a5e;
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private WindowManager.LayoutParams params(int w,int h,int flags){
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(w,h,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,flags,PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.TOP|Gravity.LEFT;p.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;return p;
    }
    private int screenW(){return wm.getCurrentWindowMetrics().getBounds().width();}
    private int screenH(){return wm.getCurrentWindowMetrics().getBounds().height();}
    private TextView label(String s,int size,int color,int bg){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setTypeface(null,Typeface.BOLD);t.setGravity(Gravity.CENTER);t.setBackground(MainActivity.shape(bg,dp(18)));return t;
    }
    @Override protected void onServiceConnected(){super.onServiceConnected();wm=(WindowManager)getSystemService(WINDOW_SERVICE);showBubble();}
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
    private void cancel(){generation++;busy=false;hideMenu();clearOverlay();restoreBubble();}
    private boolean password(AccessibilityNodeInfo node,int[] count){
        if(node==null)return false;try{if(++count[0]>2000)return false;if(node.isPassword())return true;for(int i=0;i<node.getChildCount();i++){if(password(node.getChild(i),count))return true;}return false;}finally{node.recycle();}
    }
    private boolean blocked(){
        KeyguardManager k=(KeyguardManager)getSystemService(KEYGUARD_SERVICE);
        if(k!=null&&k.isKeyguardLocked())return true;
        return password(getRootInActiveWindow(),new int[]{0});
    }
    private void capture(String target){
        hideMenu();clearOverlay();
        if(blocked()){notice("此页面无法翻译：密码或锁屏页面");return;}
        busy=true;int token=++generation;int width=screenW(),height=screenH();
        if(bubble!=null)bubble.setVisibility(View.INVISIBLE);
        main.postDelayed(()->{
            if(dead||generation!=token)return;
            if(blocked()){failure(token,"此页面无法翻译");return;}
            try{takeScreenshot(Display.DEFAULT_DISPLAY,getMainExecutor(),new TakeScreenshotCallback(){
                @Override public void onSuccess(ScreenshotResult result){
                    Bitmap bitmap=null;HardwareBuffer buf=result.getHardwareBuffer();
                    try{Bitmap hw=Bitmap.wrapHardwareBuffer(buf,result.getColorSpace());if(hw!=null){bitmap=hw.copy(Bitmap.Config.ARGB_8888,false);hw.recycle();}}catch(RuntimeException ignored){}finally{buf.close();}
                    if(bitmap==null){failure(token,"无法读取画面");return;}
                    if(dead||generation!=token){bitmap.recycle();return;}
                    final Bitmap captured=bitmap;restoreBubble();bubble.setText("…");bubble.setContentDescription("取消翻译");
                    try{worker.execute(()->process(captured,target,token,width,height));}catch(RejectedExecutionException e){captured.recycle();failure(token,"翻译服务已关闭");}
                }
                @Override public void onFailure(int code){failure(token,"此页面无法翻译，请稍后重试");}
            });}catch(RuntimeException e){failure(token,"无法读取画面");}
        },220);
    }
    private static final class Piece{final Rect box;final String text;Piece(Rect b,String t){box=new Rect(b);text=t;}}
    private void process(Bitmap bitmap,String target,int token,int width,int height){
        List<Piece> pieces=new ArrayList<>();int failures=0;int bw=bitmap.getWidth(),bh=bitmap.getHeight();
        try(Engine engine=new Engine()){
            TextRecognizer ocr=TextRecognition.getClient(new ChineseTextRecognizerOptions.Builder().build());
            try{
                Text result=Tasks.await(ocr.process(InputImage.fromBitmap(bitmap,0)),30,TimeUnit.SECONDS);
                for(Text.TextBlock block:result.getTextBlocks()){
                    if(dead||generation!=token)return;
                    Rect r=block.getBoundingBox();String raw=block.getText();if(r==null||r.top<dp(28)||r.bottom>bh-dp(24)||raw.trim().isEmpty())continue;
                    try{String translated=engine.translate(raw,target);if(!translated.isEmpty()&&!translated.equals(raw))pieces.add(new Piece(r,translated));}catch(Exception e){failures++;}
                }
            }finally{ocr.close();}
        }catch(Exception e){failure(token,"文字识别失败，请重试");return;}finally{bitmap.recycle();}
        final int failed=failures;
        main.post(()->{
            if(dead||generation!=token)return;
            if(screenW()!=width||screenH()!=height||blocked()){cancel();return;}
            busy=false;restoreBubble();
            if(pieces.isEmpty()){notice(failed>0?"翻译未完成，请检查语言模型":"没有需要翻译的文字");return;}
            overlay=new TranslationView(this,pieces,bw,bh);
            WindowManager.LayoutParams p=params(-1,-1,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
            wm.addView(overlay,p); // Place floating control above translation surface.
            if(bubble!=null){remove(bubble);wm.addView(bubble,bubbleParams);bubble.setText("原文");bubble.setTextSize(17);bubble.setContentDescription("恢复原文");}
            if(failed>0)notice("部分文字未能翻译");
        });
    }
    private void failure(int token,String message){main.post(()->{if(dead||generation!=token)return;busy=false;restoreBubble();notice(message);});}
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
    @Override public void onAccessibilityEvent(AccessibilityEvent e){
        if(e==null)return;CharSequence pkg=e.getPackageName();if(pkg==null||getPackageName().contentEquals(pkg))return;
        int type=e.getEventType();
        if(type==AccessibilityEvent.TYPE_VIEW_SCROLLED){if(busy||overlay!=null)cancel();return;}
        if(type==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED){String next=pkg.toString();if(!next.equals(activePackage)){activePackage=next;cancel();}else if(overlay!=null||busy)cancel();}
    }
    @Override public void onInterrupt(){cancel();}
    @Override public void onDestroy(){dead=true;generation++;worker.shutdownNow();hideMenu();clearOverlay();remove(bubble);bubble=null;super.onDestroy();}
}
