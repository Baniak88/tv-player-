package pl.tvplayer;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Start page: tabs, one row whose selected title opens into a large card, and what is on television now.
 * Every row is a single focusable view that moves its own selection, so focus cannot get lost while pictures and lists arrive.
 */
final class TvShowcase extends LinearLayout {
    interface Actions {
        void open(Channel channel);
        void all(String tab);
        void options(Channel channel);
        void picture(String url);
        void source();
    }
    /** One tab of the showcase; `more` names its last card. */
    record Tab(String key,String title,List<Channel> items,String more) {}
    private static final DateTimeFormatter CLOCK=DateTimeFormatter.ofPattern("HH:mm");
    private static String clock(long seconds) { return CLOCK.withZone(ZoneId.systemDefault()).format(Instant.ofEpochSecond(seconds)); }

    private final Actions actions; private final TvFacts facts;
    private final Chips chips; private final Lead lead; private final Low low; private final LinearLayout laterRow; private final TextView lowTitle; private final FrameLayout lowBox;
    private List<Tab> tabs=Collections.emptyList(); private List<Channel> stations=Collections.emptyList(); private Map<String,LibraryStore.Watched> watched=Collections.emptyMap();
    private final Map<String,Integer> places=new HashMap<>(); private String tab=""; private boolean moved,welcome;
    private final Runnable tick=new Runnable() { public void run() { removeCallbacks(this); if(!isAttachedToWindow()) return; low.refresh(); lead.refresh(); postDelayed(this,30000); } };

    TvShowcase(Context context,TvFacts facts,Actions actions) {
        super(context); this.actions=actions; this.facts=facts; setOrientation(VERTICAL); setClipChildren(false); setClipToPadding(false);
        chips=new Chips(context); addView(chips,new LayoutParams(-1,dp(31)));
        lead=new Lead(context); LayoutParams stage=new LayoutParams(-1,0,1); stage.topMargin=dp(12); addView(lead,stage);
        lowTitle=text("Teraz na żywo",18,Ui.TEXT); lowTitle.setTypeface(null,Typeface.BOLD); lowTitle.setIncludeFontPadding(false); LayoutParams titleAt=new LayoutParams(-1,-2); titleAt.topMargin=dp(20); titleAt.bottomMargin=dp(11); addView(lowTitle,titleAt);
        lowBox=new FrameLayout(context); lowBox.setClipChildren(false); addView(lowBox,new LayoutParams(-1,dp(66)));
        low=new Low(context); lowBox.addView(low,new FrameLayout.LayoutParams(-1,-1));
        laterRow=new LinearLayout(context); laterRow.setVisibility(GONE); lowBox.addView(laterRow,new FrameLayout.LayoutParams(-1,-1));
    }
    private int dp(float n) { return Ui.dp(getContext(),n); }
    private TextView text(String value,float size,int color) { return Ui.text(getContext(),value,size,color); }
    private static TextView line(TextView view,int lines) { view.setMaxLines(lines); view.setEllipsize(TextUtils.TruncateAt.END); view.setIncludeFontPadding(false); return view; }
    private ProgressBar bar() { ProgressBar bar=new ProgressBar(getContext(),null,android.R.attr.progressBarStyleHorizontal); bar.setMax(1000); bar.setProgressTintList(ColorStateList.valueOf(Ui.TV_GOLD)); bar.setProgressBackgroundTintList(ColorStateList.valueOf(0x66FFFFFF)); return bar; }
    private static int part(long at,long whole) { return (int)Math.max(0,Math.min(1000,at*1000/Math.max(1,whole))); }

    /** Replaces the contents; the open title and the row with focus stay where they were. */
    void submit(List<Tab> next,List<Channel> live,Map<String,LibraryStore.Watched> history,String message,String about,boolean welcome) {
        Channel open=lead.current(); tabs=next; watched=history; this.welcome=welcome; if(!tabs.isEmpty()) lead.message("","");
        boolean known=false; for(Tab item:tabs) known|=item.key().equals(tab); if(!known || !moved && !tabs.isEmpty()) tab=tabs.isEmpty()?"":tabs.get(0).key();
        low.submit(live); show(open); if(tabs.isEmpty()) lead.message(message,about); tick.run();
    }
    private Tab current() { for(Tab item:tabs) if(item.key().equals(tab)) return item; return null; }
    private void show(Channel keep) {
        chips.submit(); Tab now=current(); List<Channel> items=now==null?Collections.emptyList():now.items(); int index=Math.max(0,Math.min(places.getOrDefault(tab,0),items.size()-1));
        if(keep!=null) for(int i=0;i<items.size();i++) if(items.get(i).url().equals(keep.url())) index=i;
        lead.submit(items,now==null?"":now.more(),index); boolean live=tab.equals("live"); laterRow.setVisibility(live?VISIBLE:GONE); low.setVisibility(!live && !stations.isEmpty()?VISIBLE:GONE); low.reachable(!live && !stations.isEmpty());
        if(low.isFocused() && low.getVisibility()!=VISIBLE) lead.requestFocus();
        lowTitle.setText(live?"Później na tym kanale":"Teraz na żywo"); lowTitle.setVisibility(live?later(lead.current())?VISIBLE:INVISIBLE:stations.isEmpty()?INVISIBLE:VISIBLE);
    }
    private void choose(String key) { if(key.equals(tab)) return; places.put(tab,lead.index); moved=true; tab=key; show(null); }
    /** Opens a tab at a remembered card, for example after a film. */
    void restore(String key,int index) { for(Tab item:tabs) if(item.key().equals(key)) { tab=key; moved=true; places.put(key,index); show(null); return; } }
    String tab() { return tab; }
    int index() { return lead.index; }
    boolean moved() { return moved; }
    boolean focusCurrent() { return lead.requestFocus(); }
    /** The title or channel under the remote; null on a tab and on the last card. */
    Channel selected() { return low.isFocused()?low.selected():chips.isFocused()?null:lead.selected(); }
    /** Left on the first card belongs to the menu. */
    boolean atStart() { return chips.isFocused()?chips.index==0:low.isFocused()?low.index==0:lead.index==0; }
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); post(tick); }
    @Override protected void onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow(); }

    /** Keys shared by the three rows. */
    private abstract class Strip extends ViewGroup {
        int index; private final Paint ring=new Paint(Paint.ANTI_ALIAS_FLAG);
        Strip(Context context) { super(context); setFocusable(true); setFocusableInTouchMode(true); setClipChildren(false); setClipToPadding(false); setWillNotDraw(false); setDefaultFocusHighlight(); ring.setStyle(Paint.Style.STROKE); }
        private void setDefaultFocusHighlight() { if(android.os.Build.VERSION.SDK_INT>=26) setDefaultFocusHighlightEnabled(false); }
        /** Android forgets the touch-mode half when a view stops being focusable. */
        void reachable(boolean on) { setFocusable(on); setFocusableInTouchMode(on); }
        abstract int count(); abstract void step(int by); abstract void click(); abstract Channel selected();
        @Override public boolean onKeyDown(int code,KeyEvent event) {
            switch(code) {
                case KeyEvent.KEYCODE_DPAD_LEFT: if(index>0) { moved=true; step(-1); } return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT: if(index<count()-1) { moved=true; step(1); } return true;
                case KeyEvent.KEYCODE_DPAD_UP: if(event.getRepeatCount()==0) { moved=true; if(this==low) lead.requestFocus(); else if(this==lead && !tabs.isEmpty()) chips.requestFocus(); } return true;
                case KeyEvent.KEYCODE_DPAD_DOWN: if(event.getRepeatCount()==0) { moved=true; if(this==chips) lead.requestFocus(); else if(this==lead && low.isFocusable()) low.requestFocus(); } return true;
                case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER: if(event.getRepeatCount()==0) event.startTracking(); return true;
                default: return super.onKeyDown(code,event);
            }
        }
        @Override public boolean onKeyLongPress(int code,KeyEvent event) { if(selected()!=null) { actions.options(selected()); return true; } return false; }
        @Override public boolean onKeyUp(int code,KeyEvent event) {
            if(code!=KeyEvent.KEYCODE_DPAD_CENTER && code!=KeyEvent.KEYCODE_ENTER && code!=KeyEvent.KEYCODE_NUMPAD_ENTER) return super.onKeyUp(code,event);
            if(event.isTracking() && !event.isCanceled()) performClick(); return true;
        }
        @Override public boolean performClick() { super.performClick(); click(); return true; }
        @Override protected void onFocusChanged(boolean focused,int direction,Rect from) { super.onFocusChanged(focused,direction,from); invalidate(); }
        void ring(Canvas canvas,float left,float top,float right,float bottom,float radius) {
            float gap=dp(2),stroke=dp(2.5f),out=gap+stroke/2; ring.setStrokeWidth(gap*1.5f); ring.setColor(Ui.shade(0xE6)); canvas.drawRoundRect(left-gap*.6f,top-gap*.6f,right+gap*.6f,bottom+gap*.6f,radius+gap*.6f,radius+gap*.6f,ring);
            ring.setStrokeWidth(stroke); ring.setColor(Ui.TV_GOLD); canvas.drawRoundRect(left-out,top-out,right+out,bottom+out,radius+out,radius+out,ring);
        }
        @Override public CharSequence getAccessibilityClassName() { return "android.widget.Button"; }
        void say(String text) { setContentDescription(text); }
    }

    /** "Nowe filmy", "Nowe seriale", "Oglądaj dalej", "Na żywo". */
    private final class Chips extends Strip {
        private final Runnable resting=() -> { if(isFocused() && index<tabs.size()) choose(tabs.get(index).key()); };
        Chips(Context context) { super(context); }
        int count() { return tabs.size(); }
        Channel selected() { return null; }
        void submit() {
            removeAllViews(); for(Tab item:tabs) { boolean on=item.key().equals(tab); if(on && !isFocused()) index=tabs.indexOf(item); TextView chip=line(text(item.title(),14,on?Ui.ON_ACCENT:Ui.SOFT),1); chip.setGravity(Gravity.CENTER); chip.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL)); chip.setPadding(dp(14),0,dp(14),0); chip.setBackground(Ui.shape(getContext(),on?0xFFFFFFFF:0x1AFFFFFF,16,0)); addView(chip); }
            index=Math.max(0,Math.min(index,tabs.size()-1)); describe(); reachable(!tabs.isEmpty()); requestLayout(); invalidate();
        }
        private void describe() { say(tabs.isEmpty()?"":tabs.get(index).title()); }
        @Override protected void onMeasure(int width,int height) { int h=MeasureSpec.getSize(height); for(int i=0;i<getChildCount();i++) getChildAt(i).measure(MeasureSpec.UNSPECIFIED,MeasureSpec.makeMeasureSpec(h,MeasureSpec.EXACTLY)); setMeasuredDimension(MeasureSpec.getSize(width),h); }
        @Override protected void onLayout(boolean changed,int l,int t,int r,int b) { int x=0; for(int i=0;i<getChildCount();i++) { View chip=getChildAt(i); chip.layout(x,0,x+chip.getMeasuredWidth(),b-t); x+=chip.getMeasuredWidth()+dp(8); } }
        @Override protected void dispatchDraw(Canvas canvas) { super.dispatchDraw(canvas); if(isFocused() && index<getChildCount()) { View chip=getChildAt(index); ring(canvas,chip.getLeft(),0,chip.getRight(),getHeight(),getHeight()/2f); } }
        void step(int by) { index+=by; describe(); invalidate(); removeCallbacks(resting); postDelayed(resting,220); }
        void click() { if(index<tabs.size()) choose(tabs.get(index).key()); lead.requestFocus(); }
        @Override protected void onFocusChanged(boolean focused,int direction,Rect from) { if(focused) for(int i=0;i<tabs.size();i++) if(tabs.get(i).key().equals(tab)) index=i; if(!focused && index<tabs.size()) { removeCallbacks(resting); choose(tabs.get(index).key()); } describe(); super.onFocusChanged(focused,direction,from); }
    }

    /** Poster or channel card of the showcase at rest. */
    private final class Card extends FrameLayout {
        final Channel channel; final ImageView image; final TextView title,small; ProgressBar bar; TextView left;
        Card(Context context,Channel channel,String more) {
            super(context); this.channel=channel; setClipToOutline(true); setBackground(more!=null || channel.kind().equals("tv")?Look.card(context,13):ghost()); if(more!=null) setBackground(Ui.shape(context,0x14FFFFFF,13,0x24FFFFFF));
            image=new ImageView(context); image.setScaleType(ImageView.ScaleType.CENTER_CROP); addView(image,new LayoutParams(-1,-1));
            if(more!=null) { small=null; LinearLayout copy=new LinearLayout(context); copy.setOrientation(LinearLayout.VERTICAL); copy.setGravity(Gravity.CENTER); ImageView arrow=new ImageView(context); arrow.setImageDrawable(new NavIcon(NavIcon.FORWARD,dp(24),Ui.TV_GOLD)); copy.addView(arrow,new LinearLayout.LayoutParams(dp(24),dp(24))); title=line(text(more,16,Ui.TEXT),2); title.setGravity(Gravity.CENTER); title.setPadding(dp(12),dp(12),dp(12),0); title.setTypeface(null,Typeface.BOLD); copy.addView(title); addView(copy,new LayoutParams(-1,-1)); return; }
            boolean live=channel.kind().equals("tv"); LibraryStore.Watched seen=watched.get(channel.url());
            if(!live) { View shade=new View(context); shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0,Ui.shade(0x33),Ui.shade(0xEB)})); LayoutParams half=new LayoutParams(-1,dp(150),Gravity.BOTTOM); addView(shade,half); }
            LinearLayout copy=new LinearLayout(context); copy.setOrientation(LinearLayout.VERTICAL); copy.setPadding(dp(13),0,dp(13),dp(15));
            title=line(text(live?"":NewestTitles.bare(name(channel))[1],live?17:16,Ui.TEXT),3); title.setTypeface(null,Typeface.BOLD); title.setShadowLayer(dp(3),0,dp(1),0x99000000); copy.addView(title);
            small=line(text(seen!=null && !seen.series().isEmpty()?EpisodeQueue.label(channel.name()):"",13,Ui.SOFT),1); small.setPadding(0,dp(4),0,0); small.setVisibility(small.getText().length()==0?GONE:VISIBLE); copy.addView(small);
            bar=bar(); LinearLayout.LayoutParams barAt=new LinearLayout.LayoutParams(-1,dp(3)); barAt.topMargin=dp(live?14:9); copy.addView(bar,barAt); addView(copy,new LayoutParams(-1,-2,Gravity.BOTTOM));
            if(live) {
                LinearLayout head=new LinearLayout(context); head.setGravity(Gravity.CENTER_VERTICAL); head.setPadding(dp(13),dp(13),dp(13),0); TextView name=line(text(station(channel),14,Ui.TV_GOLD),2); name.setTypeface(null,Typeface.BOLD); head.addView(name,new LinearLayout.LayoutParams(0,-2,1));
                left=line(text("",12,Ui.MUTED),1); left.setPadding(dp(8),0,0,0); head.addView(left); addView(head,new LayoutParams(-1,-2,Gravity.TOP)); guide(GuideRepository.get(context).peek(channel,false));
            } else { WatchProgress.Entry saved=WatchProgress.read(context,channel.url()); boolean started=!saved.completed() && saved.position()>60000; bar.setVisibility(started && saved.duration()>0?VISIBLE:GONE); bar.setProgress(part(saved.position(),saved.duration())); }
        }
        void guide(GuideRepository.Data data) { Guide.Program now=now(data); title.setText(now==null?data==null?"":"Brak informacji o programie":now.title()); title.setTextColor(now==null?Ui.MUTED:Ui.TEXT); bar.setVisibility(now==null?INVISIBLE:VISIBLE); left.setText(now==null?"":TvFacts.length(now.end()-System.currentTimeMillis()/1000)); if(now!=null) bar.setProgress(part(System.currentTimeMillis()/1000-now.start(),now.end()-now.start())); }
    }
    private GradientDrawable ghost() { GradientDrawable shape=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xFF24435F,0xFF0F2136}); shape.setCornerRadius(dp(13)); shape.setStroke(Math.max(1,dp(1)),0x24FFFFFF); return shape; }
    private String name(Channel channel) { LibraryStore.Watched seen=watched.get(channel.url()); return seen!=null && !seen.series().isEmpty()?seen.series():channel.name(); }
    private String artwork(Channel channel) { LibraryStore.Watched seen=watched.get(channel.url()); return seen!=null && !seen.art().isEmpty()?seen.art():channel.logo(); }
    /** "PL| TVN FHD" → "TVN": quality and country are small marks of the open card. */
    static String station(Channel channel) { String name=NewestTitles.bare(channel.name())[1].replaceAll("(?i)\\b(fhd|uhd|hd|sd|4k|hevc|h265|raw|vip)\\b|[ᴴᴰᵁᴿᴬᵂ⁶⁰]+"," ").replaceAll("\\s+"," ").trim(); return name.isEmpty()?channel.name():name; }
    private static List<String> marks(Channel channel) { List<String> marks=new ArrayList<>(); String tag=NewestTitles.bare(channel.name())[0]; if(!tag.isEmpty()) marks.add(tag); if(channel.kind().equals("tv")) for(String quality:new String[]{"4K","UHD","FHD","HD"}) if(channel.name().toUpperCase(Locale.ROOT).matches(".*\\b"+quality+"\\b.*")) { if(!marks.contains(quality)) marks.add(quality); break; } return marks; }
    static Guide.Program now(GuideRepository.Data data) { long time=System.currentTimeMillis()/1000; Guide.Program found=null; if(data!=null) for(Guide.Program program:data.programs()) if(program.current(time)) found=program; return found; }
    static List<Guide.Program> next(GuideRepository.Data data,int limit) { long time=System.currentTimeMillis()/1000; List<Guide.Program> found=new ArrayList<>(); if(data!=null) for(Guide.Program program:data.programs()) if(program.start()>time) found.add(program); found.sort(Comparator.comparingLong(Guide.Program::start)); return found.size()>limit?found.subList(0,limit):found; }

    private final class Lead extends Strip {
        private final Hero hero; private final Paint ghosts=new Paint(Paint.ANTI_ALIAS_FLAG); private List<Channel> items=Collections.emptyList(); private String more=""; private Card[] cards={}; private float[] from={},to={},at={}; private float heroFrom,heroTo,heroAt; private ValueAnimator slide; private int card,open,gap;
        private final Runnable resting=this::rest;
        Lead(Context context) { super(context); hero=new Hero(context); addView(hero); }
        int count() { return items.isEmpty()?0:items.size()+(more.isEmpty()?0:1); }
        private int opened() { return Math.max(0,Math.min(index,items.size()-1)); }
        Channel current() { return items.isEmpty()?null:items.get(opened()); }
        Channel selected() { return index<items.size()?items.get(index):null; }
        void message(String title,String about) { hero.message(title,about); say(title); invalidate(); }
        void submit(List<Channel> next,String last,int position) {
            boolean same=next.size()==items.size() && last.equals(more); for(int i=0;same && i<next.size();i++) same=next.get(i).equals(items.get(i)); boolean end=index>=items.size() && !items.isEmpty() && same;
            items=next; more=last; index=end?index:Math.max(0,position); if(slide!=null) slide.cancel();
            for(Card old:cards) removeView(old); cards=new Card[count()]; for(int i=0;i<cards.length;i++) { cards[i]=new Card(getContext(),i<items.size()?items.get(i):null,i<items.size()?null:more); addView(cards[i],i); }
            from=new float[cards.length]; to=new float[cards.length]; at=new float[cards.length]; place(false); settle(); requestLayout();
        }
        @Override protected void onMeasure(int width,int height) {
            int w=MeasureSpec.getSize(width),h=MeasureSpec.getSize(height); card=Math.round(h*.664f); open=Math.min(Math.round(h*1.518f),Math.max(card,w*6/10)); gap=dp(12);
            for(Card item:cards) item.measure(MeasureSpec.makeMeasureSpec(card,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(h,MeasureSpec.EXACTLY)); hero.measure(MeasureSpec.makeMeasureSpec(open,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(h,MeasureSpec.EXACTLY)); setMeasuredDimension(w,h);
        }
        @Override protected void onLayout(boolean changed,int l,int t,int r,int b) { for(Card item:cards) item.layout(0,0,card,b-t); hero.layout(0,0,open,b-t); if(slide==null || !slide.isRunning()) place(false); pictures(); }
        /** The open card stands first; near the end the row stops at its last card instead of leaving a gap. */
        private void place(boolean animate) {
            if(slide!=null) slide.cancel(); int chosen=opened(),step=card+gap; float scroll=Math.min(chosen*step,Math.max(0,(cards.length-1)*step+open-getWidth())); heroFrom=heroAt; heroTo=chosen*step-scroll;
            for(int i=0;i<cards.length;i++) { from[i]=at[i]; to[i]=i*step+(i>chosen?open-card:0)-scroll; }
            if(!animate || !isLaidOut()) { move(1); return; }
            slide=ValueAnimator.ofFloat(0,1); slide.setDuration(190); slide.setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)); slide.addUpdateListener(a -> move((Float)a.getAnimatedValue())); slide.start();
        }
        private void move(float part) {
            int chosen=opened(); heroAt=heroFrom+(heroTo-heroFrom)*part; hero.setTranslationX(heroAt);
            for(int i=0;i<cards.length;i++) { at[i]=from[i]+(to[i]-from[i])*part; cards[i].setTranslationX(at[i]); cards[i].setVisibility(i==chosen && i<items.size() || at[i]<=-card || at[i]>getWidth()+dp(200)?INVISIBLE:VISIBLE); } invalidate();
        }
        void step(int by) { int before=opened(); index+=by; if(opened()!=before) { place(true); pictures(); settle(); } else { describe(); invalidate(); } }
        private void describe() { say(index>=items.size() && !items.isEmpty()?more:items.isEmpty()?hero.spoken():(current().kind().equals("tv")?station(current()):NewestTitles.bare(name(current()))[1])); }
        /** Pictures of the cards near the open one; the others give their memory back. */
        private void pictures() {
            if(card<=0) return; int chosen=opened(); for(int i=0;i<items.size();i++) if(!items.get(i).kind().equals("tv")) ImageLoader.get(getContext()).load(i>=chosen-2 && i<=chosen+5?artwork(items.get(i)):"",cards[i].image,card,getHeight());
        }
        private void settle() { describe(); removeCallbacks(resting); facts.cancel(); Channel channel=current(); if(channel==null) return; hero.show(channel,facts.peek(channel)); postDelayed(resting,380); }
        private void rest() {
            Channel channel=current(); if(channel==null || !isAttachedToWindow()) return; actions.picture(channel.kind().equals("tv")?"":artwork(channel)); guides();
            if(TvFacts.describable(channel) && facts.peek(channel)==null) facts.request(channel,found -> { if(channel==current()) hero.show(channel,found); });
        }
        /** Programme for the open channel and for the cards beside it. */
        private void guides() {
            if(!tab.equals("live")) return; int chosen=opened(); for(int i=chosen;i<Math.min(items.size(),chosen+4);i++) { final Card target=cards[i]; final Channel channel=items.get(i); GuideRepository.get(getContext()).request(channel,false,data -> { if(target.getParent()!=this) return; target.guide(data); if(channel==current()) { hero.show(channel,null); lowTitle.setVisibility(later(channel)?VISIBLE:INVISIBLE); } }); }
        }
        void refresh() { if(!tab.equals("live") || items.isEmpty()) return; guides(); }
        void click() { if(items.isEmpty()) { if(welcome) actions.source(); } else if(index>=items.size()) actions.all(tab); else actions.open(items.get(index)); }
        @Override protected void dispatchDraw(Canvas canvas) {
            canvas.save(); canvas.clipRect(-dp(7),-dp(7),getWidth()+dp(200),getHeight()+dp(7));
            if(items.isEmpty()) { ghosts.setColor(0x0DFFFFFF); for(float x=open+gap;x<getWidth()+dp(40);x+=card+gap) canvas.drawRoundRect(x,0,x+card,getHeight(),dp(13),dp(13),ghosts); }
            super.dispatchDraw(canvas); boolean last=index>=items.size() && !items.isEmpty(); float left=last?at[index]:heroAt; if(isFocused()) ring(canvas,left,0,left+(last?card:open),getHeight(),dp(13)); canvas.restore();
        }
    }

    /** The open card: a wide picture when the provider has one, otherwise the whole poster on its own blurred colours. */
    private final class Hero extends FrameLayout {
        private final ImageView blur,poster,wide; private final View shade; private final LinearLayout head,copy; private final TextView title,line,plot; private final ProgressBar bar; private String art="",picture="";
        private final class Picture extends ImageView {
            private final Paint fade=new Paint(); private final boolean soft;
            Picture(Context context,boolean soft) { super(context); this.soft=soft; fade.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN)); }
            @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) { super.onSizeChanged(w,h,oldW,oldH); fade.setShader(new LinearGradient(0,0,w*.55f,0,new int[]{0,0x73000000,0xFF000000},new float[]{0,.45f,1},Shader.TileMode.CLAMP)); }
            /** The left edge of a poster melts into its own blurred colours. */
            @Override protected void onDraw(Canvas canvas) { if(!soft || getDrawable()==null) { super.onDraw(canvas); return; } int layer=canvas.saveLayer(0,0,getWidth(),getHeight(),null); super.onDraw(canvas); canvas.drawRect(0,0,getWidth(),getHeight(),fade); canvas.restoreToCount(layer); }
            @Override public void setImageDrawable(Drawable drawable) { super.setImageDrawable(drawable); arrange(); }
        }
        Hero(Context context) {
            super(context); setClipToOutline(true); setBackground(Look.card(context,13));
            blur=new ImageView(context); blur.setScaleType(ImageView.ScaleType.CENTER_CROP); addView(blur,new LayoutParams(-1,-1));
            poster=new Picture(context,true); poster.setScaleType(ImageView.ScaleType.CENTER_CROP); addView(poster,new LayoutParams(1,-1,Gravity.END));
            wide=new Picture(context,false); wide.setScaleType(ImageView.ScaleType.CENTER_CROP); addView(wide,new LayoutParams(-1,-1));
            shade=new View(context); addView(shade,new LayoutParams(-1,-1));
            copy=new LinearLayout(context); copy.setOrientation(LinearLayout.VERTICAL); copy.setPadding(dp(21),dp(16),dp(21),dp(19)); addView(copy,new LayoutParams(-1,-2,Gravity.BOTTOM));
            head=new LinearLayout(context); head.setGravity(Gravity.CENTER_VERTICAL); copy.addView(head,new LinearLayout.LayoutParams(-1,-2));
            title=line(text("",31,0xFFFFFFFF),2); title.setTypeface(Typeface.create("sans-serif",Typeface.BOLD)); title.setLetterSpacing(-.02f); title.setPadding(0,dp(8),0,dp(8)); title.setShadowLayer(dp(5),0,dp(1),0x80000000); copy.addView(title,new LinearLayout.LayoutParams(-2,-2));
            line=line(text("",14,0xFFFFFFFF),1); line.setShadowLayer(dp(3),0,dp(1),0x99000000); copy.addView(line);
            bar=bar(); LinearLayout.LayoutParams barAt=new LinearLayout.LayoutParams(dp(210),dp(3)); barAt.topMargin=dp(9); copy.addView(bar,barAt);
            plot=line(text("",14,Ui.SOFT),3); plot.setLineSpacing(0,1.2f); plot.setPadding(0,dp(9),0,0); plot.setShadowLayer(dp(3),0,dp(1),0x99000000); copy.addView(plot,new LinearLayout.LayoutParams(-1,-2));
        }
        @Override protected void onMeasure(int width,int height) {
            int w=MeasureSpec.getSize(width),h=MeasureSpec.getSize(height); poster.getLayoutParams().width=h*2/3; plot.setMaxWidth(w*66/100); title.setMaxWidth(w*72/100); super.onMeasure(width,height);
        }
        String spoken() { return title.getText()+(plot.getText().length()==0?"":". "+plot.getText()); }
        private void arrange() { // called while the constructor is still running, too
            if(shade==null) return; Drawable art=wide.getDrawable(); boolean big=art!=null && art.getIntrinsicWidth()>art.getIntrinsicHeight()*1.2f,small=poster.getDrawable()!=null; wide.setVisibility(big?VISIBLE:INVISIBLE); poster.setVisibility(big?INVISIBLE:VISIBLE);
            if(!big && !small) { shade.setBackground(null); return; }
            GradientDrawable below=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0,Ui.shade(0x40),Ui.shade(0xD9)}),beside=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,big?new int[]{Ui.shade(0xD1),Ui.shade(0x80),0}:new int[]{Ui.shade(0xB3),Ui.shade(0x80),0});
            shade.setBackground(new LayerDrawable(new Drawable[]{beside,below}));
        }
        private void chip(String value,int color,int fill,boolean bold) { TextView chip=line(text(value,11,color),1); chip.setTypeface(null,bold?Typeface.BOLD:Typeface.NORMAL); chip.setPadding(dp(7),dp(3),dp(7),dp(3)); chip.setBackground(Ui.shape(getContext(),fill,5,0)); LinearLayout.LayoutParams at=new LinearLayout.LayoutParams(-2,-2); at.rightMargin=dp(8); head.addView(chip,at); }
        private void kind(String value) { TextView kind=line(text(value,14,Ui.TV_GOLD),1); kind.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL)); kind.setShadowLayer(dp(3),0,dp(1),0x99000000); LinearLayout.LayoutParams at=new LinearLayout.LayoutParams(-2,-2); at.rightMargin=dp(8); head.addView(kind,at); }
        private void words(String name,String facts,String about) { title.setText(name); title.setTextSize(name.length()>40?22:name.length()>26?26:31); line.setText(facts); line.setVisibility(facts.isEmpty()?GONE:VISIBLE); plot.setText(about); plot.setVisibility(about.isEmpty()?GONE:VISIBLE); }
        void message(String name,String about) { if(name.isEmpty()) return; pictures("",""); head.removeAllViews(); bar.setVisibility(GONE); words(name,"",about); }
        private void pictures(String own,String large) {
            if(getHeight()==0 && !own.isEmpty()) { post(() -> { if(own.equals(art)) { art=""; picture=""; pictures(own,large); } }); art=own; return; }
            ImageLoader loader=ImageLoader.get(getContext()); if(!own.equals(art) || own.isEmpty()) { art=own; loader.load(own,blur,32,32); loader.load(own,poster,getHeight()*2/3,getHeight()); } if(!large.equals(picture) || large.isEmpty()) { picture=large; loader.load(large,wide,getWidth(),getHeight()); }
        }
        void show(Channel channel,TvFacts.Facts found) {
            TvFacts.Facts about=found==null?TvFacts.Facts.NONE:found; boolean live=channel.kind().equals("tv"); head.removeAllViews();
            if(live) {
                GuideRepository.Data data=GuideRepository.get(getContext()).peek(channel,false); Guide.Program now=now(data); long time=System.currentTimeMillis()/1000; chip("●  NA ŻYWO",0xFFFFFFFF,0xC9090B10,true); TextView chip=(TextView)head.getChildAt(0); android.text.SpannableString dot=new android.text.SpannableString(chip.getText()); dot.setSpan(new android.text.style.ForegroundColorSpan(0xFFFF424F),0,1,0); chip.setText(dot); if(now!=null) kind(station(channel));
                for(String mark:marks(channel)) chip(mark,0xFFD5DDE0,0x2EFFFFFF,true); pictures("",""); List<Guide.Program> after=next(data,1);
                words(now==null?station(channel):now.title(),now==null?data==null?"":"Brak informacji o programie":clock(now.start())+" – "+clock(now.end())+"  ·  jeszcze "+TvFacts.length(now.end()-time),now==null?"":!now.description().trim().isEmpty()?now.description().trim():after.isEmpty()?"":"Następnie "+clock(after.get(0).start())+"  "+after.get(0).title());
                bar.setVisibility(now==null?GONE:VISIBLE); if(now!=null) bar.setProgress(part(time-now.start(),now.end()-now.start())); return;
            }
            LibraryStore.Watched seen=watched.get(channel.url()); WatchProgress.Entry saved=WatchProgress.read(getContext(),channel.url()); boolean started=!saved.completed() && saved.position()>60000,series=channel.kind().equals("series"),fresh=tab.equals("movie") && tabTitle().startsWith("Nowe") || tab.equals("series") && tabTitle().startsWith("Nowe");
            kind(started || tab.equals("recent")?"Oglądaj dalej":series?fresh?"Nowy serial":"Serial":fresh?"Nowy film":"Film"); for(String mark:marks(channel)) chip(mark,0xFFD5DDE0,0x2EFFFFFF,true);
            List<String> line=new ArrayList<>(); if(seen!=null && !seen.series().isEmpty()) line.add(EpisodeQueue.label(channel.name())); String known=about.line(!started); if(!known.isEmpty()) line.add(known); if(started && saved.duration()>saved.position()) line.add("zostało "+TvFacts.length((saved.duration()-saved.position())/1000));
            words(NewestTitles.bare(name(channel))[1],String.join("  ·  ",line),about.plot().trim()); bar.setVisibility(started && saved.duration()>0?VISIBLE:GONE); bar.setProgress(part(saved.position(),saved.duration()));
            String own=artwork(channel); pictures(own.isEmpty()?about.cover():own,about.backdrop().replaceFirst("(image\\.tmdb\\.org/t/p/)(original|w1920[^/]*)/","$1w1280/"));
        }
    }
    private String tabTitle() { Tab now=current(); return now==null?"":now.title(); }

    /** Channels with what they show now. */
    private final class Low extends Strip {
        private final List<View> cards=new ArrayList<>(); private float shift; private int width;
        Low(Context context) { super(context); }
        int count() { return stations.isEmpty()?0:stations.size()+1; }
        Channel selected() { return index<stations.size()?stations.get(index):null; }
        void submit(List<Channel> next) {
            boolean same=next.equals(stations); String kept=selected()==null?"":selected().url(); if(same) { refresh(); return; } stations=next; removeAllViews(); cards.clear(); int found=0;
            for(int i=0;i<count();i++) { View card=i<stations.size()?new Air(getContext(),stations.get(i)):all(); if(i<stations.size() && stations.get(i).url().equals(kept)) found=i; cards.add(card); addView(card); } index=found; describe(); scroll(false); requestLayout(); refresh();
        }
        private View all() { TextView all=line(text("Wszystkie kanały  ›",15,Ui.TEXT),1); all.setGravity(Gravity.CENTER); all.setBackground(Ui.shape(getContext(),0x14FFFFFF,10,0x24FFFFFF)); return all; }
        private final class Air extends LinearLayout {
            final Channel channel; final TextView name,left,title; final ProgressBar bar;
            Air(Context context,Channel channel) {
                super(context); this.channel=channel; setOrientation(VERTICAL); setPadding(dp(12),dp(10),dp(12),dp(10)); setBackground(Look.card(context,10)); LinearLayout head=new LinearLayout(context); head.setGravity(Gravity.CENTER_VERTICAL); addView(head,new LayoutParams(-1,-2));
                name=line(text(station(channel),12.5f,Ui.TV_GOLD),1); name.setTypeface(null,Typeface.BOLD); head.addView(name,new LayoutParams(0,-2,1)); left=line(text("",12,Ui.MUTED),1); left.setPadding(dp(8),0,0,0); head.addView(left);
                title=line(text("",15,Ui.TEXT),1); title.setTypeface(null,Typeface.BOLD); title.setPadding(0,dp(6),0,0); addView(title,new LayoutParams(-1,0,1)); bar=bar(); addView(bar,new LayoutParams(-1,dp(3))); guide(GuideRepository.get(context).peek(channel,false));
            }
            void guide(GuideRepository.Data data) { Guide.Program now=now(data); long time=System.currentTimeMillis()/1000; title.setText(now==null?data==null?"":"Brak informacji o programie":now.title()); title.setTextColor(now==null?Ui.MUTED:Ui.TEXT); title.setTypeface(null,now==null?Typeface.NORMAL:Typeface.BOLD); left.setText(now==null?"":TvFacts.length(now.end()-time)); bar.setVisibility(now==null?INVISIBLE:VISIBLE); if(now!=null) bar.setProgress(part(time-now.start(),now.end()-now.start())); if(index<cards.size() && cards.get(index)==this) describe(); }
        }
        /** Asks only for the cards that can be seen. */
        void refresh() { if(getVisibility()!=VISIBLE || width==0) return; for(int i=0;i<stations.size();i++) { float x=i*(width+dp(12))-shift; if(x<-width || x>getWidth()) continue; final Air card=(Air)cards.get(i); GuideRepository.get(getContext()).request(card.channel,false,data -> { if(card.getParent()==this) card.guide(data); }); } }
        private void describe() { Channel channel=selected(); if(channel==null) { say(stations.isEmpty()?"":"Wszystkie kanały"); return; } Air card=(Air)cards.get(index); say(station(channel)+(card.title.getText().length()==0?"":", "+card.title.getText())); }
        @Override protected void onMeasure(int w,int h) { int all=MeasureSpec.getSize(w),high=MeasureSpec.getSize(h),before=width; width=(all-dp(12)*3)/4; for(View card:cards) card.measure(MeasureSpec.makeMeasureSpec(width,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(high,MeasureSpec.EXACTLY)); setMeasuredDimension(all,high); if(before!=width) post(() -> { scroll(false); refresh(); }); }
        @Override protected void onLayout(boolean changed,int l,int t,int r,int b) { for(int i=0;i<cards.size();i++) { int x=i*(width+dp(12)); cards.get(i).layout(x,0,x+width,b-t); } }
        private void scroll(boolean animate) { int step=width+dp(12),seen=4; float wanted=shift; if(index*step<wanted) wanted=index*step; if((index-seen+1)*step>wanted) wanted=(index-seen+1)*step; if(width==0) wanted=0; shift=wanted; for(View card:cards) { card.animate().cancel(); if(animate) card.animate().translationX(-shift).setDuration(170).setUpdateListener(a -> invalidate()).start(); else card.setTranslationX(-shift); } invalidate(); }
        void step(int by) { index+=by; describe(); scroll(true); refresh(); }
        void click() { if(index>=stations.size()) actions.all("live"); else actions.open(stations.get(index)); }
        @Override protected void dispatchDraw(Canvas canvas) { canvas.save(); canvas.clipRect(-dp(7),-dp(7),getWidth()+dp(200),getHeight()+dp(7)); super.dispatchDraw(canvas); if(isFocused() && index<cards.size()) { View card=cards.get(index); float x=card.getLeft()+card.getTranslationX(); ring(canvas,x,0,x+card.getWidth(),getHeight(),dp(10)); } canvas.restore(); }
    }
    /** What the open channel shows afterwards. */
    private boolean later(Channel channel) {
        laterRow.removeAllViews(); if(channel==null || !channel.kind().equals("tv")) return false; List<Guide.Program> rows=next(GuideRepository.get(getContext()).peek(channel,false),4);
        for(int i=0;i<4;i++) { LinearLayout box=new LinearLayout(getContext()); box.setOrientation(VERTICAL); box.setPadding(dp(12),dp(11),dp(12),dp(8)); if(i<rows.size()) { Guide.Program p=rows.get(i); box.setBackground(Ui.shape(getContext(),0x12FFFFFF,10,0)); TextView time=line(text(clock(p.start()),13,Ui.TV_GOLD),1); time.setTypeface(null,Typeface.BOLD); box.addView(time); TextView name=line(text(p.title(),15,Ui.TEXT),1); name.setPadding(0,dp(7),0,0); box.addView(name); } LayoutParams at=new LayoutParams(0,-1,1); at.rightMargin=dp(i<3?12:0); laterRow.addView(box,at); }
        return !rows.isEmpty();
    }
}
