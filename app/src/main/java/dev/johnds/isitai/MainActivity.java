package dev.johnds.isitai;

import android.app.Activity;
import android.os.Bundle;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.Color;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

public final class MainActivity extends Activity {
    private static final int INK=0xff151515, BLUE=0xff7983fa, CORAL=0xffff7475, YELLOW=0xffffe67c,
        GRAY=0xff616164, WHITE=0xffffffff;
    private static final int MAX_CHARS=30000;
    private final ExecutorService scanner=Executors.newSingleThreadExecutor();
    private final ExecutorService downloads=Executors.newSingleThreadExecutor();
    private final Detector detector=new Detector();
    private Future<?> activeScan;
    private ModelStore store;
    private ModelStore.Model selected=ModelStore.Model.SMALL, activeDownload;
    private AtomicBoolean cancelDownload;
    private int percentage, scanGeneration;
    private Typeface pixel;
    private LinearLayout root, settingsRows, reportFooter;
    private EditText input;
    private String draft="", submitted="";
    private String screen="home", settingsBack="home";
    private Detector.Result result;
    private ModelStore.Model reportModel;
    private String reportState="", downloadError="";

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        pixel=Typeface.createFromAsset(getAssets(),"PixelifySans.ttf");
        store=new ModelStore(this);
        if("LARGE".equals(getPreferences(MODE_PRIVATE).getString("selected","SMALL"))) selected=ModelStore.Model.LARGE;
        showHome();
    }

    private int dp(float x){return (int)(getResources().getDisplayMetrics().density*x+0.5f);}
    private GradientDrawable fill(int color, int border){
        GradientDrawable d=new GradientDrawable();
        d.setColor(color);if(border>0)d.setStroke(dp(border),INK);return d;
    }
    private void clickable(View v,int color,int border,Runnable action){
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x30000000),fill(color,border),fill(Color.WHITE,0)));
        v.setFocusable(true);
        v.setOnClickListener(w->action.run());
        v.setAccessibilityDelegate(new View.AccessibilityDelegate(){
            @Override public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info){
                super.onInitializeAccessibilityNodeInfo(host,info);info.setClassName("android.widget.Button");
            }
        });
    }
    private TextView label(String text,float size){
        TextView t=new TextView(this);t.setText(text);t.setTextColor(INK);t.setTypeface(pixel);
        t.setTextSize(size);t.setGravity(Gravity.CENTER);t.setIncludeFontPadding(false);return t;
    }
    private TextView button(String text,float size,int color,Runnable action){
        TextView t=label(text,size);clickable(t,color,3,action);return t;
    }
    private LinearLayout.LayoutParams row(int height){return new LinearLayout.LayoutParams(-1,height<0?height:dp(height));}
    private void init(String newScreen,String title,Runnable back){
        screen=newScreen;
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(WHITE);root.setFocusableInTouchMode(true);
        setContentView(root);
        FrameLayout header=new FrameLayout(this);header.setBackgroundColor(BLUE);
        root.addView(header,row(108));
        TextView heading=label(title,back==null?46:39);
        FrameLayout.LayoutParams headP=new FrameLayout.LayoutParams(-1,-1);
        if (back != null) headP.setMargins(dp(65),0,dp(15),0);
        header.addView(heading,headP);
        if(back!=null){
            RetroIcon arrow=new RetroIcon(this,false);arrow.setContentDescription("Back");
            FrameLayout.LayoutParams ar=new FrameLayout.LayoutParams(dp(48),dp(48),Gravity.CENTER_VERTICAL|Gravity.LEFT);
            ar.leftMargin=dp(24);
            header.addView(arrow,ar);clickable(arrow,YELLOW,3,back);
        }
        View rule=new View(this);rule.setBackgroundColor(INK);root.addView(rule,row(4));
    }
    private LinearLayout.LayoutParams bodyBox(){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,0,1);p.setMargins(dp(28),dp(24),dp(28),dp(22));return p;
    }
    private void showHome(){
        init("home","Is It AI?",null);
        input=new EditText(this);
        input.setSaveEnabled(false);
        input.setTypeface(pixel);input.setTextSize(20);input.setTextColor(INK);input.setHintTextColor(INK);
        input.setSingleLine(false);input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
            | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        if(android.os.Build.VERSION.SDK_INT>=26)input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        input.setGravity(Gravity.TOP|Gravity.LEFT);
        input.setPadding(dp(12),dp(11),dp(12),dp(12));
        input.setBackground(fill(CORAL,3));input.setHint("Paste text here...");
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(MAX_CHARS)});
        input.setText(draft);input.setSelection(input.length());root.addView(input,bodyBox());
        LinearLayout actions=new LinearLayout(this);actions.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams a=new LinearLayout.LayoutParams(-1,dp(60));
        a.setMargins(dp(28),0,dp(28),dp(30));root.addView(actions,a);
        TextView check=button("Check",37,YELLOW,this::check);
        actions.addView(check,new LinearLayout.LayoutParams(dp(166),-1));
        RetroIcon gear=new RetroIcon(this,true);gear.setContentDescription("Settings");
        LinearLayout.LayoutParams g=new LinearLayout.LayoutParams(dp(60),-1);g.leftMargin=dp(16);
        actions.addView(gear,g);
        clickable(gear,GRAY,3,()->{captureInput();openSettings("home");});
        root.requestFocus();
    }
    private void captureInput(){
        if(input!=null){draft=input.getText().toString();
            InputMethodManager imm=(InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);
            imm.hideSoftInputFromWindow(input.getWindowToken(),0);
            input.clearFocus();
        }
    }
    private void check(){
        captureInput();
        if(draft.trim().isEmpty()){input.requestFocus();((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE))
            .showSoftInput(input,InputMethodManager.SHOW_IMPLICIT);return;}
        submitted=draft; result=null;
        ModelStore.Model model=selected; reportModel=model;
        int generation=++scanGeneration;
        if(!store.has(model)){reportState="missing";showReport();return;}
        reportState="loading";showReport();
        String snapshot=submitted;
        if(activeScan!=null)activeScan.cancel(true);
        activeScan=scanner.submit(()->{
            try{
                Detector.Result newResult=detector.run(getAssets(),store.file(model),snapshot);
                runOnUiThread(()->{
                    if(isDestroyed()||generation!=scanGeneration)return;
                    result=newResult;reportState="score";
                    if(screen.equals("report"))drawReportFooter();
                });
            }catch(Exception|LinkageError e){
                android.util.Log.w("IsItAI","Local model could not run ("+e.getClass().getSimpleName()+")");
                runOnUiThread(()->{
                    if(isDestroyed()||generation!=scanGeneration)return;
                    reportState="error";
                    if(screen.equals("report"))drawReportFooter();
                });
            }
        });
    }
    private void reportBack(){scanGeneration++;if(activeScan!=null)activeScan.cancel(true);showHome();}
    private void showReport(){
        init("report","Report",this::reportBack);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        scroll.setBackground(fill(CORAL,3));scroll.setPadding(dp(13),dp(13),dp(13),dp(13));
        TextView text=label(submitted,21);
        text.setGravity(Gravity.TOP|Gravity.LEFT);text.setTextIsSelectable(true);
        text.setLineSpacing(dp(3),1f);
        scroll.addView(text,new ScrollView.LayoutParams(-1,-2));root.addView(scroll,bodyBox());
        reportFooter=new LinearLayout(this);reportFooter.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams p=row(70);p.setMargins(dp(28),0,dp(28),dp(28));root.addView(reportFooter,p);
        drawReportFooter();
    }
    private void drawReportFooter(){
        reportFooter.removeAllViews();
        if(reportState.equals("score")){
            boolean large=reportModel==ModelStore.Model.LARGE;
            double fillLevel=large?(double)result.aboveCutoff/result.windows:result.signal;
            ScoreBar bar=new ScoreBar(this,fillLevel);bar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            reportFooter.addView(bar,row(29));
            String summary=large
                ? (result.aboveCutoff==0?"1B: Below AI cutoff":result.aboveCutoff==result.windows?"1B: Above AI cutoff":"1B: Mixed signal")
                : String.format(java.util.Locale.getDefault(),"150M signal: %+.1f",result.logit);
            TextView metric=label(summary,23);metric.setBackground(fill(YELLOW,3));
            metric.setContentDescription(summary+(large?", not proof of authorship":", raw model score, not a probability"));
            reportFooter.addView(metric,row(41));
        }else if(reportState.equals("missing")){
            TextView b=button("Download model",25,YELLOW,()->openSettings("report"));
            reportFooter.addView(b,new LinearLayout.LayoutParams(-1,-1));
        }else if(reportState.equals("error")){
            TextView t=button("Model error · Settings",21,YELLOW,()->openSettings("report"));
            reportFooter.addView(t,new LinearLayout.LayoutParams(-1,-1));
        }else{
            ProgressBar p=new ProgressBar(this);p.setIndeterminateTintList(ColorStateList.valueOf(BLUE));
            p.setContentDescription("Checking text");
            LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(dp(36),dp(36));q.gravity=Gravity.CENTER;
            q.topMargin=dp(16);reportFooter.addView(p,q);
        }
    }
    private void openSettings(String from){
        settingsBack=from;
        init("settings","Settings",this::settingsBack);
        ScrollView scroll=new ScrollView(this);
        settingsRows=new LinearLayout(this);settingsRows.setOrientation(LinearLayout.VERTICAL);
        settingsRows.setPadding(dp(28),dp(24),dp(28),dp(28));scroll.addView(settingsRows);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));drawSettings();
    }
    private void settingsBack(){
        if(settingsBack.equals("report") && reportState.equals("missing") && store.has(selected))check();
        else if(settingsBack.equals("report"))showReport();
        else showHome();
    }
    private void drawSettings(){
        settingsRows.removeAllViews();
        for(ModelStore.Model model:ModelStore.Model.values()){
            LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(dp(8),dp(8),dp(10),dp(8));r.setBackground(fill(CORAL,3));
            LinearLayout.LayoutParams box=row(84);box.bottomMargin=dp(13);settingsRows.addView(r,box);
            RadioButton radio=new RadioButton(this);
            radio.setText(model.label);radio.setContentDescription("Use "+model.label);
            radio.setTypeface(pixel);radio.setTextSize(25);radio.setTextColor(INK);radio.setButtonTintList(ColorStateList.valueOf(INK));
            radio.setChecked(selected==model);r.addView(radio,new LinearLayout.LayoutParams(0,-1,1));
            radio.setOnClickListener(v->{
                selected=model;getPreferences(MODE_PRIVATE).edit().putString("selected",model.name()).apply();drawSettings();
            });
            boolean downloaded=store.has(model), working=activeDownload==model;
            String status=working?(cancelDownload.get()?"Stopping":percentage+"% · Cancel"):downloaded?"Remove":"Get · "+model.size;
            TextView action=button(status,17,YELLOW,()->{
                if(working){cancelDownload.set(true);drawSettings();}
                else if(downloaded){
                    new android.app.AlertDialog.Builder(this).setMessage("Remove "+model.label+"?")
                        .setNegativeButton("Keep",null).setPositiveButton("Remove",(d,w)->remove(model)).show();
                }else if(activeDownload==null)startDownload(model);
            });
            action.setContentDescription(working?"Cancel "+model.label+" download":downloaded?"Remove "+model.label:"Download "+model.label);
            if(activeDownload!=null&&!working&&!downloaded){action.setEnabled(false);action.setAlpha(.6f);}
            r.addView(action,new LinearLayout.LayoutParams(dp(123),dp(49)));
        }
        if(!downloadError.isEmpty()){
            TextView error=label(downloadError,17);error.setGravity(Gravity.LEFT);settingsRows.addView(error,row(-2));
        }
    }
    private void remove(ModelStore.Model model){
        try{store.remove(model);downloadError="";}
        catch(java.io.IOException e){downloadError="Couldn’t remove "+model.label+".";}
        drawSettings();
    }
    private void startDownload(ModelStore.Model model){
        activeDownload=model;percentage=0;downloadError="";
        cancelDownload=new AtomicBoolean(); AtomicBoolean cancel=cancelDownload;
        drawSettings();
        downloads.execute(()->{
            String problem="";
            try {store.download(model,cancel,n->runOnUiThread(()->{
                if(isDestroyed())return;
                percentage=n;
                if(screen.equals("settings"))drawSettings();
            }));}
            catch(CancellationException ignored){}
            catch(Exception e){problem=e.getMessage()!=null && e.getMessage().equals("Not enough storage.")
                ?"Not enough storage.":"Download failed. Try again.";}
            String message=problem;
            runOnUiThread(()->{
                if(isDestroyed())return;
                activeDownload=null;downloadError=message;
                if(screen.equals("settings"))drawSettings();
            });
        });
    }
    @Override public void onBackPressed(){
        if(screen.equals("settings"))settingsBack();else if(screen.equals("report"))reportBack();else super.onBackPressed();
    }
    @Override protected void onDestroy(){
        scanGeneration++;
        if(cancelDownload!=null)cancelDownload.set(true);
        scanner.shutdownNow();downloads.shutdownNow();super.onDestroy();
    }
    private final class RetroIcon extends View {
        final boolean cog;
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        RetroIcon(Context c,boolean cog){super(c);this.cog=cog;}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float scale=Math.min(getWidth(),getHeight())/24f;
            canvas.save();canvas.translate(getWidth()/2f,getHeight()/2f);canvas.scale(scale,scale);
            p.setColor(INK);p.setStyle(Paint.Style.FILL);
            if(cog){
                // Pixel chamfers, eight teeth and an open, square-centered hub.
                Path outline=new Path();
                int[][] pos={{-2,-7},{2,-7},{2,-5},{4,-4},{6,-5},{7,-3},{5,-2},{5,2},{7,3},{6,5},
                    {4,4},{2,5},{2,7},{-2,7},{-2,5},{-4,4},{-6,5},{-7,3},{-5,2},{-5,-2},{-7,-3},{-6,-5},{-4,-4},{-2,-5}};
                for(int i=0;i<pos.length;i++){if(i==0)outline.moveTo(pos[i][0],pos[i][1]);else outline.lineTo(pos[i][0],pos[i][1]);}
                outline.close();outline.addRect(-2,-2,2,2,Path.Direction.CW);outline.setFillType(Path.FillType.EVEN_ODD);canvas.drawPath(outline,p);
            }else{
                Path left=new Path();left.moveTo(-7,0);left.lineTo(0,-7);left.lineTo(4,-7);left.lineTo(4,-4);
                left.lineTo(0,0);left.lineTo(4,4);left.lineTo(4,7);left.lineTo(0,7);left.close();canvas.drawPath(left,p);
            }
            canvas.restore();
        }
    }
    private final class ScoreBar extends View {
        private final double fraction;
        private final Paint paint=new Paint();
        ScoreBar(Context context,double fraction){super(context);this.fraction=fraction;}
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);int border=dp(3);
            paint.setColor(INK);c.drawRect(0,0,getWidth(),getHeight(),paint);
            paint.setColor(GRAY);c.drawRect(border,border,getWidth()-border,getHeight()-border,paint);
            float x=border+(float)fraction*(getWidth()-2*border);
            paint.setColor(BLUE);c.drawRect(border,border,x,getHeight()-border,paint);
            if(fraction>0&&fraction<1){paint.setColor(INK);c.drawRect(x,border,Math.min(getWidth()-border,x+border),getHeight()-border,paint);}
        }
    }
}
