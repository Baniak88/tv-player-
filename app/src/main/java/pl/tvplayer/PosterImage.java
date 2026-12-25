package pl.tvplayer;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.widget.ImageView;

/** Fills its frame when the artwork is roughly poster shaped; anything else stays whole instead of being cut. */
class PosterImage extends ImageView {
    PosterImage(Context context) { super(context); setScaleType(ScaleType.FIT_CENTER); }
    @Override protected void onDraw(Canvas canvas) {
        Drawable image=getDrawable(); int width=getWidth(),height=getHeight();
        if(image==null || width<=0 || height<=0 || image.getIntrinsicWidth()<=0 || image.getIntrinsicHeight()<=0) { super.onDraw(canvas); return; }
        float x=(float)width/image.getIntrinsicWidth(),y=(float)height/image.getIntrinsicHeight(),fill=Math.max(x,y)/Math.min(x,y);
        if(fill>1.22f) { super.onDraw(canvas); return; }
        canvas.save(); canvas.scale(fill,fill,width/2f,height/2f); super.onDraw(canvas); canvas.restore();
    }
}
