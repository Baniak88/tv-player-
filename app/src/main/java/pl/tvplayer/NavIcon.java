package pl.tvplayer;

import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Line icons for the navigation on every device, drawn in code like the home tile icons. */
final class NavIcon extends Drawable {
    static final int HOME=0,TV=1,MOVIE=2,SERIES=3,SEARCH=4,OPTIONS=5,BACK=6,FORWARD=7,FULL=8,SHRINK=9,PAUSE=10,PLAY=11,INFO=12;
    private final int kind,size;
    private final Paint stroke=new Paint(Paint.ANTI_ALIAS_FLAG),fill=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Drawable tile;

    NavIcon(int kind,int size,int color) {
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
        } else if(kind==BACK || kind==FORWARD) {
            float tip=kind==BACK?.32f:.68f,end=1-tip; Path arrow=new Path(); arrow.moveTo(s*end,s*.16f); arrow.lineTo(s*tip,s*.5f); arrow.lineTo(s*end,s*.84f); canvas.drawPath(arrow,stroke);
        } else if(kind==FULL || kind==SHRINK) {
            float corner=kind==FULL?.14f:.38f,arm=kind==FULL?.38f:.14f;
            for(int x=0;x<2;x++) for(int y=0;y<2;y++) { float cx=x==0?corner:1-corner,cy=y==0?corner:1-corner,ax=x==0?arm:1-arm,ay=y==0?arm:1-arm; Path edge=new Path(); edge.moveTo(s*ax,s*cy); edge.lineTo(s*cx,s*cy); edge.lineTo(s*cx,s*ay); canvas.drawPath(edge,stroke); }
        } else if(kind==PAUSE) {
            canvas.drawRoundRect(s*.24f,s*.16f,s*.41f,s*.84f,s*.05f,s*.05f,fill); canvas.drawRoundRect(s*.59f,s*.16f,s*.76f,s*.84f,s*.05f,s*.05f,fill);
        } else if(kind==PLAY) {
            Path play=new Path(); play.moveTo(s*.27f,s*.13f); play.lineTo(s*.86f,s*.5f); play.lineTo(s*.27f,s*.87f); play.close(); canvas.drawPath(play,fill);
        } else if(kind==INFO) {
            canvas.drawCircle(s*.5f,s*.5f,s*.4f,stroke); canvas.drawCircle(s*.5f,s*.31f,s*.055f,fill); canvas.drawLine(s*.5f,s*.47f,s*.5f,s*.70f,stroke);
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
