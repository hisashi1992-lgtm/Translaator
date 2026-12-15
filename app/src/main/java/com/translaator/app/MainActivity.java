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
import android.net.Uri;
import java.util.concurrent.*;

public class MainActivity extends Activity {
    static final int GREEN=0xff244c32, BG=0xfff8f1e3, INK=0xff17251c, MUTED=0xff344237, PALE=0xffdce8d4;
    private TextView permission, models;
    private LinearLayout homePanel, settingsPanel;
    private ScrollView scroll;
    private boolean settingsVisible=false;
    private boolean enableAfterPermission;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    static GradientDrawable shape(int color,float radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);return d;}
    TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(null,Typeface.BOLD);return t;}
    void add(LinearLayout parent,View v,int gap){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(gap);parent.addView(v,p);}
    TextView button(String s,Runnable action){return actionButton(s,64,GREEN,Color.WHITE,false,action);}
    TextView secondary(String s,Runnable action){return actionButton(s,58,0xfffff9ed,INK,true,action);}
    TextView actionButton(String s,int height,int bg,int fg,boolean border,Runnable action){
        TextView b=text(s,20,fg,true);b.setGravity(Gravity.CENTER);b.setMinHeight(dp(height));b.setPadding(dp(12),dp(10),dp(12),dp(10));
        GradientDrawable background=shape(bg,dp(12));if(border)background.setStroke(dp(1),0xffbfc7b8);b.setBackground(background);
        b.setOnClickListener(v->action.run());b.setFocusable(true);return b;
    }
    void showSettings(boolean show){
        settingsVisible=show;homePanel.setVisibility(show?View.GONE:View.VISIBLE);settingsPanel.setVisibility(show?View.VISIBLE:View.GONE);
        scroll.post(()->scroll.scrollTo(0,0));
    }
    @Override public void onBackPressed(){if(settingsVisible)showSettings(false);else super.onBackPressed();}
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putBoolean("settingsVisible",settingsVisible);out.putBoolean("enableAfterPermission",enableAfterPermission);}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);scroll.setForceDarkAllowed(false);
        LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(20),dp(24),dp(20),dp(24));scroll.addView(root);
        root.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets inset=i.getInsets(WindowInsets.Type.systemBars());v.setPadding(dp(20)+inset.left,dp(24)+inset.top,dp(20)+inset.right,dp(24)+inset.bottom);return i;});
        homePanel=new LinearLayout(this);homePanel.setOrientation(1);root.addView(homePanel,new LinearLayout.LayoutParams(-1,-2));
        settingsPanel=new LinearLayout(this);settingsPanel.setOrientation(1);root.addView(settingsPanel,new LinearLayout.LayoutParams(-1,-2));
        add(homePanel,text("一键中文",34,INK,true),8);
        add(homePanel,text("看不懂的文字，点一下变中文。",18,INK,false),16);
        LinearLayout intro=new LinearLayout(this);intro.setOrientation(1);intro.setPadding(dp(18),dp(18),dp(18),dp(18));intro.setBackground(shape(PALE,dp(16)));
        add(intro,text("翻译成中文",24,INK,true),10);
        add(intro,text("① 开启悬浮按钮",19,INK,false),8);
        add(intro,text("② 点击 OFF，允许共享",19,INK,false),8);
        add(intro,text("③ 选择翻译，查看中文",19,INK,false),8);
        add(intro,text("④ 恢复原文，继续或停止",19,INK,false),0);
        add(homePanel,intro,16);
        permission=text("检查权限中",17,MUTED,false);add(homePanel,permission,8);
        add(homePanel,button("开启悬浮按钮",this::enableFloating),10);
        add(homePanel,text("待命时不共享；停止共享后仍保留悬浮按钮。",17,MUTED,false),14);
        add(homePanel,secondary("停止共享",()->{
            if(ScreenService.running)startService(new Intent(this,ScreenService.class).setAction(ScreenService.ACTION_STOP_SHARE));
            permission.setText(ScreenService.running?"屏幕共享已关闭，悬浮按钮保留":"屏幕共享已关闭，悬浮按钮未开启");
        }),12);
        add(homePanel,secondary("翻译服务设置",()->showSettings(true)),12);
        add(homePanel,actionButton("退出悬浮服务",52,0xffe0e5d8,INK,false,()->{
            stopService(new Intent(this,ScreenService.class));permission.setText("悬浮服务已关闭");
        }),12);
        add(settingsPanel,text("翻译服务设置",28,INK,true),14);
        add(settingsPanel,text("下载离线语言模型",20,INK,true),8);
        models=text(getPreferences(0).getBoolean("prepared",false)?"常用语言模型已下载":"中文、英文、马来文 · 建议 Wi-Fi",17,MUTED,false);add(settingsPanel,models,8);
        TextView download=button("下载离线语言模型",()->{});download.setOnClickListener(v->{download.setEnabled(false);models.setText("正在下载语言模型…");worker.execute(()->{try(Engine e=new Engine()){e.prepare();getPreferences(0).edit().putBoolean("prepared",true).apply();runOnUiThread(()->models.setText("常用语言模型已下载，可以离线使用。"));}catch(Exception e){runOnUiThread(()->models.setText("下载未完成，请连接网络后重试。"));}finally{runOnUiThread(()->download.setEnabled(true));}});});add(settingsPanel,download,20);
        add(settingsPanel,text("智能翻译 · Gemini AI",20,INK,true),8);
        add(settingsPanel,text(BuildConfig.GEMINI_API_KEY.isEmpty()?"普通版本 · 需配置密钥":"私人版本 · Gemini 已预配置，无需输入密钥",17,MUTED,false),8);
        add(settingsPanel,text("自动识别马来文、英文等原文，翻译为简体中文。私人版本已配置密钥，也可以输入自己的密钥。",17,MUTED,false),8);
        EditText keyField=new EditText(this);keyField.setSingleLine(true);keyField.setHint("Gemini API Key");keyField.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);keyField.setText(CloudTranslator.customKey(this));keyField.setTextColor(INK);keyField.setHintTextColor(MUTED);styleField(keyField);add(settingsPanel,keyField,8);
        add(settingsPanel,button("保存智能翻译设置",()->{getSharedPreferences(CloudTranslator.PREFS,0).edit().putString(CloudTranslator.KEY,keyField.getText().toString().trim()).apply();Toast.makeText(this,CloudTranslator.key(this).isEmpty()?"离线翻译已启用":"智能翻译已启用",Toast.LENGTH_SHORT).show();}),8);
        add(settingsPanel,button("获取 Gemini API Key",()->startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://aistudio.google.com/apikey")))),20);
        add(settingsPanel,text("OpenAI GPT 智能翻译（可选）",20,INK,true),8);
        add(settingsPanel,text("需自行部署 HTTPS 翻译网关并开通独立的 OpenAI API 计费。ChatGPT Plus 不含 API 额度。设置后优先使用 GPT；失败时切换 Gemini 或离线。请勿在此输入 OpenAI API Key。",17,MUTED,false),8);
        EditText gateway=new EditText(this);gateway.setSingleLine(true);gateway.setHint("https://your-server/translate");gateway.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);gateway.setText(CloudTranslator.gptUrl(this));gateway.setTextColor(INK);gateway.setHintTextColor(MUTED);styleField(gateway);add(settingsPanel,gateway,8);
        EditText gatewayToken=new EditText(this);gatewayToken.setSingleLine(true);gatewayToken.setHint("网关访问令牌（非 API Key）");gatewayToken.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);gatewayToken.setText(CloudTranslator.gptToken(this));gatewayToken.setTextColor(INK);gatewayToken.setHintTextColor(MUTED);styleField(gatewayToken);add(settingsPanel,gatewayToken,8);
        add(settingsPanel,button("保存 GPT 网关设置",()->{
            String url=gateway.getText().toString().trim(),token=gatewayToken.getText().toString().trim();
            if(!url.isEmpty()&&(!url.startsWith("https://")||token.isEmpty())){Toast.makeText(this,"请输入 HTTPS 网关及访问令牌",Toast.LENGTH_SHORT).show();return;}
            getSharedPreferences(CloudTranslator.PREFS,0).edit().putString(CloudTranslator.GPT_URL,url).putString(CloudTranslator.GPT_TOKEN,url.isEmpty()?"":token).apply();
            Toast.makeText(this,url.isEmpty()?"GPT 已关闭":"GPT 网关设置已保存",Toast.LENGTH_SHORT).show();
        }),20);
        add(settingsPanel,text("隐私：仅在主动选择翻译时获取画面。启用云端翻译时，识别出的文字将发送到所配置的 GPT 网关或 Google Gemini；截图不上传。不要翻译密码或付款页面。",17,MUTED,false),0);
        add(settingsPanel,secondary("返回主设置",()->showSettings(false)),12);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        setContentView(scroll);
        enableAfterPermission=b!=null&&b.getBoolean("enableAfterPermission",false);
        showSettings(b!=null&&b.getBoolean("settingsVisible",false));
    }
    private void styleField(EditText field){
        field.setTextSize(18);field.setMinHeight(dp(54));field.setPadding(dp(14),dp(10),dp(14),dp(10));
        GradientDrawable background=shape(0xfffff9ed,dp(12));background.setStroke(dp(1),0xffbfc7b8);field.setBackground(background);
    }
    private void enableFloating(){
        if(!Settings.canDrawOverlays(this)){
            enableAfterPermission=true;
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));
            return;
        }
        try{
            startForegroundService(new Intent(this,ScreenService.class).setAction(ScreenService.ACTION_ENABLE));
            permission.setText("悬浮按钮已开启，OFF 待命时不共享屏幕");
            moveTaskToBack(true);
        }catch(RuntimeException e){permission.setText("无法开启悬浮按钮，请重试");}
    }
    @Override protected void onResume(){
        super.onResume();
        if(permission==null)return;
        permission.setText(ScreenService.running?"✓ 悬浮按钮运行中":Settings.canDrawOverlays(this)?"✓ 悬浮按钮权限已开启":"请先开启悬浮按钮权限");
        if(enableAfterPermission){enableAfterPermission=false;if(Settings.canDrawOverlays(this))enableFloating();}
    }
    @Override protected void onDestroy(){worker.shutdown();super.onDestroy();}
}
