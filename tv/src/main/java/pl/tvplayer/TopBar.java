package pl.tvplayer;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import java.util.function.IntConsumer;

/** One navigation bar for TV, tablets and phones held sideways: brand and sections in a glass pill, tools on the right. */
final class TopBar {
    static final String[] LABELS={"Główna","TV","Filmy","Seriale","Szukaj","Opcje"};
    private TopBar() { }
    private static int dp(Context context,int value) { return Ui.dp(context,value); }

    static TextView brand(Context context,boolean full,float size) {
        String name=full?Ui.APP_NAME.toUpperCase(java.util.Locale.ROOT):Ui.BRAND; TextView brand=Ui.text(context,name,size,Ui.TEXT); brand.setTypeface(null,Typeface.BOLD); brand.setSingleLine(true); if(full) brand.setLetterSpacing(.04f);
        android.text.SpannableString logo=new android.text.SpannableString(name); logo.setSpan(new android.text.style.ForegroundColorSpan(Ui.TV_GOLD),0,Math.min(full?4:2,name.length()),0); brand.setText(logo); return brand;
    }
    static TextClock clock(Context context,String format,float size,int color) {
        TextClock clock=new TextClock(context); clock.setTextColor(color); clock.setTextSize(size); clock.setSingleLine(true); clock.setFormat24Hour(format); clock.setFormat12Hour(format); return clock;
    }
    /** Fills the bar and returns the six section buttons in their fixed left-to-right order. */
    static Button[] build(LinearLayout bar,int active,IntConsumer choose) {
        Context context=bar.getContext(); android.util.DisplayMetrics screen=context.getResources().getDisplayMetrics();
        float width=screen.widthPixels/screen.density/Math.max(1,context.getResources().getConfiguration().fontScale); boolean wide=width>=900; int height=dp(context,40);
        bar.removeAllViews(); bar.setGravity(Gravity.CENTER_VERTICAL); Button[] tabs=new Button[LABELS.length];
        LinearLayout pill=new LinearLayout(context); pill.setGravity(Gravity.CENTER_VERTICAL); pill.setBackground(Look.glass(context,24)); pill.setPadding(dp(context,4),dp(context,4),dp(context,4),dp(context,4));
        tabs[0]=icon(context,0,NavIcon.HOME,active==0); pill.addView(tabs[0],new LinearLayout.LayoutParams(height,height));
        TextView brand=brand(context,wide,wide?16:17); brand.setPadding(dp(context,12),0,dp(context,14),0); pill.addView(brand);
        LinearLayout sections=new LinearLayout(context); sections.setBackground(Ui.shape(context,Look.WELL,20,0)); pill.addView(sections,new LinearLayout.LayoutParams(-2,height));
        for(int i=1;i<=3;i++) { tabs[i]=section(context,LABELS[i],active==i,wide); sections.addView(tabs[i],new LinearLayout.LayoutParams(-2,-1)); }
        bar.addView(pill,new LinearLayout.LayoutParams(-2,-2)); bar.addView(new View(context),new LinearLayout.LayoutParams(0,1,1));
        if(wide) { TextClock date=clock(context,"d MMMM",15,Ui.MUTED); date.setPadding(0,0,dp(context,12),0); bar.addView(date); }
        TextClock time=clock(context,"HH:mm",17,Ui.TEXT); time.setTypeface(null,Typeface.BOLD); time.setPadding(0,0,dp(context,14),0); bar.addView(time);
        for(int i=4;i<=5;i++) {
            int kind=i==4?NavIcon.SEARCH:NavIcon.OPTIONS; tabs[i]=wide?tool(context,LABELS[i],kind):icon(context,i,kind,false);
            LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(wide?-2:height,height); size.leftMargin=dp(context,i==4?0:8); bar.addView(tabs[i],size);
        }
        for(int i=0;i<tabs.length;i++) { final int index=i; tabs[i].setId(View.generateViewId()); tabs[i].setOnClickListener(v -> choose.accept(index)); }
        for(int i=0;i<tabs.length;i++) { tabs[i].setNextFocusLeftId(tabs[Math.max(0,i-1)].getId()); tabs[i].setNextFocusRightId(tabs[Math.min(tabs.length-1,i+1)].getId()); }
        return tabs;
    }
    private static Button plain(Context context,String label) {
        Button button=Ui.button(context,label); button.setMinHeight(0); button.setMinimumHeight(0); button.setSingleLine(true); button.setFocusable(true); button.setFocusableInTouchMode(true); return button;
    }
    private static Drawable background(Context context,Drawable normal) { return Look.states(Ui.shape(context,Ui.TEXT,20,0),Ui.shape(context,0x3DFFFFFF,20,0),normal); }
    private static ColorStateList colors(int normal) { return new ColorStateList(new int[][]{new int[]{android.R.attr.state_focused},new int[]{}},new int[]{Ui.BG,normal}); }
    private static Drawable glyph(Context context,int kind,int color) {
        int size=dp(context,18); StateListDrawable states=new StateListDrawable(); states.addState(new int[]{android.R.attr.state_focused},new NavIcon(kind,size,Ui.BG)); states.addState(new int[]{},new NavIcon(kind,size,color)); states.setBounds(0,0,size,size); return states;
    }
    private static Button section(Context context,String label,boolean active,boolean wide) {
        Button tab=plain(context,label); tab.setTextSize(15); tab.setPadding(dp(context,wide?18:14),0,dp(context,wide?18:14),0); tab.setTypeface(null,active?Typeface.BOLD:Typeface.NORMAL);
        tab.setTextColor(colors(active?Ui.TEXT:0xFFD0D9DC)); tab.setBackground(background(context,active?Look.active(context,20):new ColorDrawable(0))); tab.setSelected(active); return tab;
    }
    private static Button tool(Context context,String label,int kind) {
        Button tool=plain(context,label); tool.setTextSize(14); tool.setTextColor(colors(Ui.TEXT)); tool.setPadding(dp(context,12),0,dp(context,15),0);
        tool.setCompoundDrawables(glyph(context,kind,Ui.TEXT),null,null,null); tool.setCompoundDrawablePadding(dp(context,8)); tool.setBackground(background(context,Look.glass(context,20))); return tool;
    }
    /** Round icon button. Its label stays in the view (invisible) for screen readers and remote services. */
    private static Button icon(Context context,int index,int kind,boolean active) {
        Button button=plain(context,LABELS[index]); button.setContentDescription(LABELS[index]); button.setTextSize(1); button.setTextColor(0); button.setPadding(0,0,0,0);
        int inset=dp(context,11); StateListDrawable states=new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused},new LayerDrawable(new Drawable[]{Ui.shape(context,Ui.TEXT,20,0),new InsetDrawable(new NavIcon(kind,dp(context,18),Ui.BG),inset)}));
        states.addState(new int[]{},new LayerDrawable(new Drawable[]{active?Look.active(context,20):index==0?Ui.shape(context,Look.WELL,20,0):Look.glass(context,20),new InsetDrawable(new NavIcon(kind,dp(context,18),Ui.TEXT),inset)}));
        button.setBackground(states); button.setPadding(0,0,0,0); button.setSelected(active); return button;
    }
}
