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
import android.os.Build;
import android.media.projection.MediaProjectionManager;
import android.media.projection.MediaProjectionConfig;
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
        add(root,button("允许显示悬浮按钮",()->startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())))),10);
        add(root,button("开始屏幕翻译",this::requestCapture),10);
        add(root,button("停止屏幕翻译",()->{stopService(new Intent(this,ScreenService.class));permission.setText("翻译已停止");}),16);
        models=text(getPreferences(0).getBoolean("prepared",false)?"常用语言模型已下载":"首次需要下载中文、英文和马来文模型（建议使用 Wi-Fi）",15,MUTED,false);add(root,models,8);
        TextView download=button("下载离线语言模型",()->{});download.setOnClickListener(v->{download.setEnabled(false);models.setText("正在下载语言模型…");worker.execute(()->{try(Engine e=new Engine()){e.prepare();getPreferences(0).edit().putBoolean("prepared",true).apply();runOnUiThread(()->models.setText("常用语言模型已下载，可以离线使用。"));}catch(Exception e){runOnUiThread(()->models.setText("下载未完成，请连接网络后重试。"));}finally{runOnUiThread(()->download.setEnabled(true));}});});add(root,download,20);
        add(root,text("智能翻译 · Gemini AI",20,INK,true),8);
        add(root,text(BuildConfig.GEMINI_API_KEY.isEmpty()?"普通版本 · 需配置密钥":"私人版本 · Gemini 已预配置，无需输入密钥",15,MUTED,false),8);
        add(root,text("适合马来文、英文、中文混合的工作及日常消息。私人版本已配置密钥；也可以输入自己的密钥覆盖默认设置。",15,MUTED,false),8);
        EditText keyField=new EditText(this);keyField.setSingleLine(true);keyField.setHint("Gemini API Key");keyField.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);keyField.setText(CloudTranslator.customKey(this));add(root,keyField,8);
        add(root,button("保存智能翻译设置",()->{getSharedPreferences(CloudTranslator.PREFS,0).edit().putString(CloudTranslator.KEY,keyField.getText().toString().trim()).apply();Toast.makeText(this,CloudTranslator.key(this).isEmpty()?"离线翻译已启用":"智能翻译已启用",Toast.LENGTH_SHORT).show();}),8);
        add(root,button("获取 Gemini API Key",()->startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://aistudio.google.com/apikey")))),20);
        add(root,text("OpenAI GPT 智能翻译（可选）",20,INK,true),8);
        add(root,text("需自行部署 HTTPS 翻译网关并开通独立的 OpenAI API 计费。ChatGPT Plus 不含 API 额度。设置后优先使用 GPT；失败时切换 Gemini 或离线。请勿在此输入 OpenAI API Key。",15,MUTED,false),8);
        EditText gateway=new EditText(this);gateway.setSingleLine(true);gateway.setHint("https://your-server/translate");gateway.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);gateway.setText(CloudTranslator.gptUrl(this));add(root,gateway,8);
        EditText gatewayToken=new EditText(this);gatewayToken.setSingleLine(true);gatewayToken.setHint("网关访问令牌（非 API Key）");gatewayToken.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);gatewayToken.setText(CloudTranslator.gptToken(this));add(root,gatewayToken,8);
        add(root,button("保存 GPT 网关设置",()->{
            String url=gateway.getText().toString().trim(),token=gatewayToken.getText().toString().trim();
            if(!url.isEmpty()&&(!url.startsWith("https://")||token.isEmpty())){Toast.makeText(this,"请输入 HTTPS 网关及访问令牌",Toast.LENGTH_SHORT).show();return;}
            getSharedPreferences(CloudTranslator.PREFS,0).edit().putString(CloudTranslator.GPT_URL,url).putString(CloudTranslator.GPT_TOKEN,url.isEmpty()?"":token).apply();
            Toast.makeText(this,url.isEmpty()?"GPT 已关闭":"GPT 网关设置已保存",Toast.LENGTH_SHORT).show();
        }),20);
        add(root,text("隐私：仅在主动选择翻译时获取画面。启用云端翻译时，识别出的文字将发送到所配置的 GPT 网关或 Google Gemini；截图不上传。不要翻译密码或付款页面。",15,MUTED,false),0);
        setContentView(scroll);
    }
    private void requestCapture(){
        if(!Settings.canDrawOverlays(this)){permission.setText("请先允许悬浮按钮");return;}
        if(ScreenService.running){moveTaskToBack(true);return;}
        MediaProjectionManager manager=getSystemService(MediaProjectionManager.class);
        if(manager==null){permission.setText("设备不支持屏幕共享");return;}
        Intent request=Build.VERSION.SDK_INT>=34?manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay()):manager.createScreenCaptureIntent();
        startActivityForResult(request,101);
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=101)return;
        if(result!=RESULT_OK||data==null){permission.setText("未授权屏幕共享");return;}
        if(!Settings.canDrawOverlays(this)){permission.setText("请先允许悬浮按钮");return;}
        try{
            Intent service=new Intent(this,ScreenService.class).putExtra("resultCode",result).putExtra("captureData",data);
            startForegroundService(service);
            moveTaskToBack(true);
        }catch(RuntimeException e){permission.setText("无法启动，请重新授权");}
    }
    @Override protected void onResume(){super.onResume();if(permission!=null)permission.setText(ScreenService.running?"✓ 翻译服务运行中":Settings.canDrawOverlays(this)?"✓ 悬浮按钮权限已开启":"请先开启悬浮按钮权限");}
    @Override protected void onDestroy(){worker.shutdown();super.onDestroy();}
}
