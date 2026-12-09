package pl.tvplayer;

import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Line icons for the phone's bottom navigation bar, drawn in code like the home tile icons. */
final class AndroidNavIcon extends Drawable {
    static final int HOME=0,TV=1,MOVIE=2,SERIES=3,SEARCH=4,OPTIONS=5;
    private final int kind,size;
    private final Paint stroke=new Paint(Paint.ANTI_ALIAS_FLAG),fill=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Drawable tile;

    AndroidNavIcon(int kind,int size,int color) {
        this.kind=kind; this.size=size;
        stroke.setStyle(Paint.Style.STROKE); stroke.setColor(color); stroke.setStrokeCap(Paint.Cap.ROUND); stroke.setStrokeJoin(Paint.Join.ROUND);
        fill.setStyle(Paint.Style.FILL); fill.setColor(color);
        tile=kind==TV?new TvTileIcon(TvTileIcon.TV,size,color):kind==MOVIE?new TvTileIcon(TvTileIcon.MOVIE,size,color):kind==SERIES?new TvTileIcon(TvTileIcon.SERIES,size,color):null;
        setBounds(0,0,size,size);
    }

    @Override public int getIntrinsicWidth() { return size; }
    @Override public int getIntrinsicHeight() { return size; }

    @Override public void draw(Canvas canvas) {
        Rect b=getBounds(); float s=Math.min(b.width(),b.height()); if(s<=0) return;
        if(tile!=null) { tile.setBounds(b); tile.draw(canvas); return; }
        stroke.setStrokeWidth(Math.max(2,s*.085f));
        canvas.save(); canvas.translate(b.exactCenterX()-s/2,b.exactCenterY()-s/2);
        if(kind==HOME) {
            Path roof=new Path(); roof.moveTo(s*.10f,s*.50f); roof.lineTo(s*.50f,s*.14f); roof.lineTo(s*.90f,s*.50f); canvas.drawPath(roof,stroke);
            Path house=new Path(); house.moveTo(s*.22f,s*.42f); house.lineTo(s*.22f,s*.88f); house.lineTo(s*.78f,s*.88f); house.lineTo(s*.78f,s*.42f); canvas.drawPath(house,stroke);
            canvas.drawRect(s*.42f,s*.62f,s*.58f,s*.88f,fill);
        } else if(kind==SEARCH) {
            canvas.drawCircle(s*.43f,s*.43f,s*.27f,stroke); canvas.drawLine(s*.63f,s*.63f,s*.88f,s*.88f,stroke);
        } else {
            // Options: three sliders, the usual "settings" glyph on phones.
            for(int i=0;i<3;i++) {
                float y=s*(.22f+i*.28f),knob=s*(i==1?.66f:.34f);
                canvas.drawLine(s*.10f,y,s*.90f,y,stroke); canvas.drawCircle(knob,y,s*.09f,fill);
            }
        }
        canvas.restore();
    }

    @Override public void setAlpha(int alpha) { stroke.setAlpha(alpha); fill.setAlpha(alpha); if(tile!=null) tile.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter filter) { stroke.setColorFilter(filter); fill.setColorFilter(filter); if(tile!=null) tile.setColorFilter(filter); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
