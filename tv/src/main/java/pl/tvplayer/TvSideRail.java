package pl.tvplayer;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import java.util.function.IntConsumer;

/** Sections on the left edge of every screen: icons at rest, the name of the focused one beside it. */
final class TvSideRail extends FrameLayout {
    static final int WIDTH=62;
    final Button[] buttons=new Button[TopBar.LABELS.length];
    private int dp(float value) { return Ui.dp(getContext(),value); }

    TvSideRail(Context context,int active,int inset,int insetTop,IntConsumer choose) {
        super(context); setBackground(Ui.shape(context,0xA6030C18,0,0)); setClipChildren(false); setClipToPadding(false); setPadding(inset,insetTop,0,insetTop);
        View line=new View(context); line.setBackgroundColor(0x12FFFFFF); addView(line,new LayoutParams(Math.max(1,dp(.5f)),-1,Gravity.END));
        View logo=new View(context); logo.setBackground(new Mark()); LayoutParams logoAt=new LayoutParams(dp(30),dp(30),Gravity.TOP|Gravity.START); logoAt.topMargin=dp(17); logoAt.leftMargin=dp(16); addView(logo,logoAt);
        LinearLayout sections=new LinearLayout(context); sections.setOrientation(LinearLayout.VERTICAL); sections.setClipChildren(false); addView(sections,new LayoutParams(dp(WIDTH),-2,Gravity.CENTER_VERTICAL|Gravity.START));
        int[] icons={NavIcon.HOME,NavIcon.TV,NavIcon.MOVIE,NavIcon.SERIES,NavIcon.SEARCH,NavIcon.OPTIONS};
        for(int i=0;i<buttons.length;i++) {
            final int index=i; Entry entry=new Entry(context,TopBar.LABELS[i],icons[i],i==active,i==buttons.length-1); entry.setId(View.generateViewId()); entry.setOnClickListener(v -> choose.accept(index)); buttons[i]=entry;
            if(i==buttons.length-1) { LayoutParams at=new LayoutParams(dp(32),dp(32),Gravity.BOTTOM|Gravity.START); at.leftMargin=dp(15); at.bottomMargin=dp(18); addView(entry,at); }
            else { LinearLayout.LayoutParams at=new LinearLayout.LayoutParams(dp(40),dp(40)); at.leftMargin=dp(11); at.bottomMargin=dp(i==buttons.length-2?0:8); sections.addView(entry,at); }
        }
        for(int i=0;i<buttons.length;i++) { buttons[i].setNextFocusUpId(buttons[Math.max(0,i-1)].getId()); buttons[i].setNextFocusDownId(buttons[Math.min(buttons.length-1,i+1)].getId()); buttons[i].setNextFocusLeftId(buttons[i].getId()); }
    }
    /** The button keeps its text for screen readers and remote services; the picture is drawn. */
    private final class Entry extends Button {
        private final NavIcon rest,on; private final boolean active,round; private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG); private final RectF box=new RectF();
        Entry(Context context,String label,int kind,boolean active,boolean round) {
            super(context); this.active=active; this.round=round; setText(label); setContentDescription(label); setBackground(null); setStateListAnimator(null); setPadding(0,0,0,0); setMinWidth(0); setMinHeight(0); setMinimumWidth(0); setMinimumHeight(0); setFocusable(true); setFocusableInTouchMode(true); setSelected(active);
            int size=dp(round?15:20); rest=new NavIcon(kind,size,round?Ui.TEXT:0xFFA1B3C6); on=new NavIcon(kind,size,Ui.TV_GOLD);
        }
        @Override protected void onDraw(Canvas canvas) {
            float w=getWidth(),h=getHeight(),radius=round?h/2:dp(11); boolean focused=isFocused(); box.set(0,0,w,h); paint.setStyle(Paint.Style.FILL);
            int fill=focused?Ui.TV_GOLD&0xFFFFFF|0x29000000:active?Ui.TV_GOLD&0xFFFFFF|0x1A000000:round?0xFF18354E:0; if(fill!=0) { paint.setColor(fill); canvas.drawRoundRect(box,radius,radius,paint); }
            if(active) { paint.setColor(Ui.TV_GOLD); canvas.drawRoundRect(-dp(11),h*.2f,-dp(8.5f),h*.8f,dp(1.5f),dp(1.5f),paint); }
            if(focused || round) { float stroke=focused?dp(2.5f):Math.max(1,dp(.5f)); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(stroke); paint.setColor(focused?Ui.TV_GOLD:0x5CAACBE6); box.inset(stroke/2,stroke/2); canvas.drawRoundRect(box,radius,radius,paint); paint.setStyle(Paint.Style.FILL); }
            NavIcon icon=focused || active?on:rest; int size=icon.getIntrinsicWidth(),x=Math.round((w-size)/2),y=Math.round((h-size)/2); icon.setBounds(x,y,x+size,y+size); icon.draw(canvas);
            if(focused) { // the name beside the icon, over the page
                CharSequence name=getText(); paint.setTextSize(dp(13)); paint.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL)); float left=w+dp(11),width=paint.measureText(name,0,name.length()),half=dp(15);
                paint.setColor(0xF511273B); canvas.drawRoundRect(left,h/2-half,left+width+dp(22),h/2+half,dp(7),dp(7),paint); paint.setColor(0xFFFFFFFF); canvas.drawText(name,0,name.length(),left+dp(11),h/2-(paint.ascent()+paint.descent())/2,paint);
            }
        }
        /** The name lies outside the button, so the rail repaints around it. */
        @Override protected void onFocusChanged(boolean focused,int direction,Rect from) { super.onFocusChanged(focused,direction,from); View root=getRootView(); if(root!=null) root.invalidate(); }
    }
    /** Yellow play sign with a cut-out, the same as in the application icon. */
    private static final class Mark extends Drawable {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        @Override public void draw(Canvas canvas) {
            Rect b=getBounds(); float s=b.width()/40f; canvas.save(); canvas.translate(b.left,b.top); canvas.scale(s,s); Path path=new Path(); path.setFillType(Path.FillType.EVEN_ODD);
            path.moveTo(5,6); path.quadTo(5,0,11,3); path.lineTo(36,17); path.quadTo(41,20,36,23); path.lineTo(11,37); path.quadTo(5,40,5,34); path.close(); path.moveTo(14,14); path.lineTo(14,26); path.lineTo(25,20); path.close();
            paint.setColor(Ui.TV_GOLD); canvas.drawPath(path,paint); canvas.restore();
        }
        @Override public void setAlpha(int alpha) { } @Override public void setColorFilter(ColorFilter filter) { } @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
