package pl.tvplayer;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.widget.ImageView;
import java.util.concurrent.*;

/**
 * Full-screen backdrop: a slate gradient that carries a heavily blurred glow of the selected title's artwork.
 * Everything is blended once into a tiny bitmap, so the screen costs a single scaled draw even on a small TV stick.
 * The glow is capped and fades out downwards, because backlit LED TVs turn brighter pictures into a glaring sheet.
 */
final class BackdropView extends ImageView {
    private static final int W=128,H=72,TOP=0xFF1D2C32,MIDDLE=0xFF111A1E,BOTTOM=0xFF080B0D;
    /** Navy: dark blue above, almost black below, with one teal glow at the top edge. */
    private static int navy(float x,float y) {
        int base=Look.mix(0xFF051829,0xFF040912,Math.min(1,y/.82f)); float dx=(x-.43f)/.806f,dy=(y+.14f)/1.612f,far=(float)Math.sqrt(dx*dx+dy*dy);
        return far<.29f?Look.mix(0xFF155471,Look.mix(base,0xFF0A3049,.9f),far/.29f):far<.67f?Look.mix(base,0xFF0A3049,.9f*(.67f-far)/.38f):base;
    }
    private final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG);
    private final Rect area=new Rect();
    /** The blur takes long enough on a TV stick to drop frames, so it never runs on the UI thread. */
    private static final ExecutorService BLENDER=Executors.newSingleThreadExecutor(task -> { Thread thread=new Thread(task,"backdrop-blend"); thread.setDaemon(true); thread.setPriority(Thread.MIN_PRIORITY); return thread; });
    private static Bitmap plain;
    private final boolean fades;
    private volatile int request;
    private Bitmap current,previous; private float shown=1; private ValueAnimator fade; private String url="";
    BackdropView(Context context) { super(context); setScaleType(ScaleType.CENTER_INSIDE); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); fades=!weakDevice(context); current=plain(); }
    private static Bitmap plain() { if(plain==null) plain=blend(null); return plain; }
    /** Sticks with up to 2 GB of memory: cross-fading two full-screen pictures costs them more frames than it is worth. */
    private static boolean weakDevice(Context context) {
        android.app.ActivityManager manager=(android.app.ActivityManager)context.getSystemService(Context.ACTIVITY_SERVICE); if(manager==null) return false;
        android.app.ActivityManager.MemoryInfo memory=new android.app.ActivityManager.MemoryInfo(); manager.getMemoryInfo(memory); return manager.isLowRamDevice() || memory.totalMem<2200L*1024*1024;
    }
    /** Uses the same size as the poster cards, so the picture normally comes straight from the memory cache. */
    void show(String artwork) {
        String next=artwork==null?"":artwork; if(next.equals(url)) return; url=next; request++;
        if(next.isEmpty()) { ImageLoader.get(getContext()).load("",this,1,1); change(plain()); }
        else ImageLoader.get(getContext()).load(next,this,Ui.dp(getContext(),132),Ui.dp(getContext(),180));
    }
    @Override public void setImageDrawable(Drawable drawable) {
        super.setImageDrawable(drawable);
        if(drawable instanceof BitmapDrawable picture && picture.getBitmap()!=null) {
            final Bitmap art=picture.getBitmap(); final int wanted=++request;
            BLENDER.execute(() -> { if(wanted!=request) return; Bitmap next=blend(art); post(() -> { if(wanted==request) change(next); }); });
        }
    }
    private void change(Bitmap next) {
        if(next==current) return; if(fade!=null) fade.cancel();
        if(!fades) { current=next; previous=null; shown=1; invalidate(); return; }
        previous=current; current=next; shown=0;
        fade=ValueAnimator.ofFloat(0,1); fade.setDuration(420); fade.addUpdateListener(a -> { shown=(Float)a.getAnimatedValue(); if(shown>=1) previous=null; invalidate(); }); fade.start();
    }
    @Override protected void onDetachedFromWindow() { if(fade!=null) { fade.cancel(); shown=1; previous=null; } super.onDetachedFromWindow(); }
    @Override protected void onDraw(Canvas canvas) {
        area.set(0,0,getWidth(),getHeight());
        if(previous!=null && shown<1) { paint.setAlpha(255); canvas.drawBitmap(previous,null,area,paint); paint.setAlpha(Math.round(shown*255)); } else paint.setAlpha(255);
        if(current!=null) canvas.drawBitmap(current,null,area,paint);
    }
    private static Bitmap blend(Bitmap art) {
        int[] glow=null;
        if(art!=null) {
            Bitmap small=Bitmap.createBitmap(W,H,Bitmap.Config.ARGB_8888); int cut=Math.max(1,Math.min(art.getHeight(),art.getWidth()*H/W)),top=(art.getHeight()-cut)/3;
            new Canvas(small).drawBitmap(art,new Rect(0,top,art.getWidth(),top+cut),new Rect(0,0,W,H),new Paint(Paint.FILTER_BITMAP_FLAG));
            glow=new int[W*H]; small.getPixels(glow,0,W,0,0,W,H); small.recycle(); int[] work=new int[W*H];
            for(int pass=0;pass<3;pass++) { blur(glow,work,W,H,1,W,13); blur(work,glow,H,W,W,1,9); }
        }
        int[] out=new int[W*H];
        for(int y=0;y<H;y++) {
            float t=y/(H-1f); int base=t<.45f?Look.mix(TOP,MIDDLE,t/.45f):Look.mix(MIDDLE,BOTTOM,(t-.45f)/.55f); float strength=(Ui.NAVY?.42f:.62f)*Math.max(0,1-t/.92f);
            for(int x=0;x<W;x++) {
                if(Ui.NAVY) base=navy(x/(W-1f),t); int color=base;
                if(glow!=null) {
                    int g=glow[y*W+x]; float light=(Color.red(g)*.3f+Color.green(g)*.59f+Color.blue(g)*.11f),cap=light>80?80/light:1;
                    // The left side stays calmer: that is where titles and lists are read.
                    color=Look.mix(base,Color.rgb(Math.round(Color.red(g)*cap),Math.round(Color.green(g)*cap),Math.round(Color.blue(g)*cap)),strength*(.55f+.45f*x/W));
                }
                out[y*W+x]=color;
            }
        }
        return Bitmap.createBitmap(out,W,H,Bitmap.Config.ARGB_8888);
    }
    /** Box blur of `lines` runs of `length` pixels; three passes in both directions approximate a Gaussian. */
    private static void blur(int[] from,int[] to,int length,int lines,int step,int next,int radius) {
        int window=radius*2+1;
        for(int line=0;line<lines;line++) {
            int start=line*next,r=0,g=0,b=0;
            for(int i=-radius;i<=radius;i++) { int c=from[start+Math.max(0,Math.min(length-1,i))*step]; r+=Color.red(c); g+=Color.green(c); b+=Color.blue(c); }
            for(int i=0;i<length;i++) {
                to[start+i*step]=Color.rgb(r/window,g/window,b/window);
                int in=from[start+Math.min(length-1,i+radius+1)*step],gone=from[start+Math.max(0,i-radius)*step];
                r+=Color.red(in)-Color.red(gone); g+=Color.green(in)-Color.green(gone); b+=Color.blue(in)-Color.blue(gone);
            }
        }
    }
}
