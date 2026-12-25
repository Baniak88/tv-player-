package pl.tvplayer;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;

/** Shared visual language: translucent glass over a slate backdrop, white focus frames and one warm accent. */
final class Look {
    /** Focus and pressed states share this frame on every device, so the selected element is never ambiguous. */
    static final int FRAME=0xFFFFFFFF, GLASS_LINE=0x29FFFFFF, WELL=0x73070B0D;
    private Look() { }

    static GradientDrawable glass(Context context,float radius) { return glass(context,radius,0x3D9FC0CB,0x1F9FC0CB,GLASS_LINE); }
    /** Quiet panel behind lists: darker than the backdrop, so text stays readable over any artwork. */
    static GradientDrawable panel(Context context,float radius) { return glass(context,radius,0x40080C0E,0x66080C0E,0x1AFFFFFF); }
    private static GradientDrawable glass(Context context,float radius,int top,int bottom,int line) {
        GradientDrawable shape=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{top,bottom});
        shape.setCornerRadius(Ui.dp(context,radius)); shape.setStroke(Math.max(1,Ui.dp(context,1)),line); return shape;
    }
    /** The current section: a soft gradient of the selection colour chosen by the user. */
    static GradientDrawable active(Context context,float radius) {
        GradientDrawable shape=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{mix(Ui.TV_SELECT,0xFFFFFFFF,.18f),Ui.TV_SELECT});
        shape.setCornerRadius(Ui.dp(context,radius)); return shape;
    }
    static GradientDrawable frame(Context context,float radius,int fill) {
        GradientDrawable shape=Ui.shape(context,fill,radius,0); shape.setStroke(Ui.dp(context,3),FRAME); return shape;
    }
    static StateListDrawable states(Drawable focused,Drawable pressed,Drawable normal) {
        StateListDrawable states=new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed},pressed);
        states.addState(new int[]{android.R.attr.state_focused},focused);
        states.addState(new int[]{},normal); return states;
    }
    /** List cursor for remote and keyboard; touch devices only see it while a row is pressed. */
    static Drawable cursor(Context context,float radius,int fill) {
        return states(frame(context,radius,fill),Ui.shape(context,0x24FFFFFF,radius,0),new ColorDrawable(0));
    }
    static int mix(int from,int to,float amount) {
        return Color.argb(Math.round(Color.alpha(from)+(Color.alpha(to)-Color.alpha(from))*amount),Math.round(Color.red(from)+(Color.red(to)-Color.red(from))*amount),
            Math.round(Color.green(from)+(Color.green(to)-Color.green(from))*amount),Math.round(Color.blue(from)+(Color.blue(to)-Color.blue(from))*amount));
    }
    /** Accent circle with a play triangle, shown on the focused poster and on episode pictures. */
    static final class Play extends Drawable {
        private final int size,circle,triangle; private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG); private int alpha=255;
        Play(int size,int circle,int triangle) { this.size=size; this.circle=circle; this.triangle=triangle; }
        @Override public void draw(Canvas canvas) {
            Rect bounds=getBounds(); float s=Math.min(size,Math.min(bounds.width(),bounds.height())),x=bounds.exactCenterX(),y=bounds.exactCenterY();
            paint.setColor(circle); paint.setAlpha(Color.alpha(circle)*alpha/255); canvas.drawCircle(x,y,s/2,paint);
            paint.setColor(triangle); paint.setAlpha(alpha); Path path=new Path(); path.moveTo(x-s*.13f,y-s*.2f); path.lineTo(x+s*.21f,y); path.lineTo(x-s*.13f,y+s*.2f); path.close(); canvas.drawPath(path,paint);
        }
        @Override public int getIntrinsicWidth() { return size; }
        @Override public int getIntrinsicHeight() { return size; }
        @Override public void setAlpha(int value) { alpha=value; invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
