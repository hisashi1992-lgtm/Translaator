package com.translaator.app;
import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.provider.Settings;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import android.text.TextUtils;
import android.content.ComponentName;
import java.util.concurrent.*;

public class MainActivity extends Activity {
    static final int GREEN=0xff006a5e, BG=0xfff3f6f4, INK=0xff182e2c, MUTED=0xff617570, PALE=0xffdbf5ec;
    private TextView permission, models;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    static GradientDrawable shape(int color,float radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);return d;}
    TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(null,Typeface.BOLD);return t;}
    void add(LinearLayout parent,View v,int gap){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(gap);parent.addView(v,p);}
    TextView button(String s,Runnable action){TextView b=text(s,19,Color.WHITE,true);b.setGravity(Gravity.CENTER);b.setMinHeight(dp(60));b.setBackground(shape(GREEN,dp(18)));b.setOnClickListener(v->action.run());return b;}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);
        LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(20),dp(24),dp(20),dp(24));scroll.addView(root);
        root.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets inset=i.getInsets(WindowInsets.Type.systemBars());v.setPadding(dp(20)+inset.left,dp(24)+inset.top,dp(20)+inset.right,dp(24)+inset.bottom);return i;});
        add(root,text("一键中文",32,INK,true),6);add(root,text("让每个应用都说中文",19,MUTED,false),20);
        LinearLayout intro=new LinearLayout(this);intro.setOrientation(1);intro.setPadding(dp(20),dp(20),dp(20),dp(20));intro.setBackground(shape(PALE,dp(22)));
        add(intro,text("译",42,GREEN,true),12);add(intro,text("看不懂？点一下。",24,INK,true),8);add(intro,text("在其他应用上选择中文或英文，即可翻译当前屏幕。",17,MUTED,false),0);add(root,intro,22);
        add(root,text("初次设置",20,INK,true),12);
        permission=text("检查权限中",16,MUTED,false);add(root,permission,8);
        add(root,button("开启屏幕翻译服务",()->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))),16);
        models=text(getPreferences(0).getBoolean("prepared",false)?"常用语言模型已下载":"首次需要下载中文、英文和马来文模型（建议使用 Wi-Fi）",15,MUTED,false);add(root,models,8);
        TextView download=button("下载离线语言模型",()->{});download.setOnClickListener(v->{download.setEnabled(false);models.setText("正在下载语言模型…");worker.execute(()->{try(Engine e=new Engine()){e.prepare();getPreferences(0).edit().putBoolean("prepared",true).apply();runOnUiThread(()->models.setText("常用语言模型已下载，可以离线使用。"));}catch(Exception e){runOnUiThread(()->models.setText("下载未完成，请连接网络后重试。"));}finally{runOnUiThread(()->download.setEnabled(true));}});});add(root,download,20);
        add(root,text("隐私：仅在你主动选择翻译时读取画面。截图和翻译内容不保存、不上传；密码和受保护页面不翻译。关闭无障碍服务即可停止浮动按钮。",15,MUTED,false),0);
        setContentView(scroll);
    }
    @Override protected void onResume(){super.onResume();String enabled=Settings.Secure.getString(getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);boolean on=false;ComponentName wanted=new ComponentName(this,ScreenService.class);if(enabled!=null)for(String s:enabled.split(":")){if(wanted.equals(ComponentName.unflattenFromString(s)))on=true;}if(permission!=null)permission.setText(on?"✓ 屏幕翻译服务已开启":"需要开启无障碍服务；无需另开悬浮窗权限。");}
    @Override protected void onDestroy(){worker.shutdown();super.onDestroy();}
}
