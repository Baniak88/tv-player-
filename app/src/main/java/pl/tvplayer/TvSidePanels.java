package pl.tvplayer;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.Executor;

/** Panels over live TV: bouquets with their channels on the left, the programme on the right. The picture stays visible through them. */
final class TvSidePanels extends FrameLayout {
    interface Actions {
        /** Plays a channel; Up and Down then go through `bouquet`. */
        void tune(Channel channel,List<Channel> bouquet,String group,boolean favorites);
        void replay(Channel archive);
        void closed();
    }
    static final long CHANNELS_MS=8000,GUIDE_MS=12000;
    private static final String FAVORITES="\u0001";
    private record Bouquet(String name,String key,int count) {}
    private final Activity activity; private final Executor worker; private final Actions actions; private final int inset;
    private final Runnable leave=() -> animate().alpha(0).setDuration(220).withEndAction(this::close).start();
    private LinearLayout channelsPanel,guidePanel; private ListView groups,channels,programmes; private TextView heading,count,note; private LinearLayout about;
    private List<Channel> pool=Collections.emptyList(),shown=Collections.emptyList(); private Set<String> favorites=Collections.emptySet(); private List<Bouquet> bouquets=Collections.emptyList();
    private Channel current,guideChannel; private String shownKey=""; private int turn; private boolean scrolling;

    TvSidePanels(Activity activity,Executor worker,int inset,Actions actions) { super(activity); this.activity=activity; this.worker=worker; this.inset=inset; this.actions=actions; setVisibility(GONE); }
    private int dp(float n) { return Ui.dp(getContext(),n); }
    private TextView text(String value,float size,int color,boolean bold) { TextView text=Ui.text(getContext(),value,size,color); text.setIncludeFontPadding(false); text.setSingleLine(true); text.setEllipsize(android.text.TextUtils.TruncateAt.END); if(bold) text.setTypeface(null,Typeface.BOLD); return text; }
    private LinearLayout column() { LinearLayout view=new LinearLayout(getContext()); view.setOrientation(LinearLayout.VERTICAL); return view; }
    private ProgressBar bar() { ProgressBar bar=new ProgressBar(getContext(),null,android.R.attr.progressBarStyleHorizontal); bar.setMax(1000); bar.setProgressTintList(ColorStateList.valueOf(Ui.TV_GOLD)); bar.setProgressBackgroundTintList(ColorStateList.valueOf(0x4DFFFFFF)); return bar; }
    private static String clock(long seconds) { return DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochSecond(seconds)); }
    private static String length(long seconds) { long minutes=Math.max(1,(seconds+59)/60); return minutes<60?minutes+" min":minutes/60+" godz."+(minutes%60==0?"":" "+minutes%60+" min"); }
    /** The picture shows through a quarter of the panel; the text keeps its contrast even over a white scene. */
    private GradientDrawable sheet() { return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xC4071421,0xCF040C16}); }
    boolean open() { return getVisibility()==VISIBLE; }

    /** Panels leave by themselves when the remote rests. */
    private void wake() { removeCallbacks(leave); animate().cancel(); setAlpha(1); postDelayed(leave,guidePanel!=null?GUIDE_MS:CHANNELS_MS); }
    void close() { if(!open()) return; turn++; removeCallbacks(leave); animate().cancel(); setAlpha(1); setVisibility(GONE); removeAllViews(); channelsPanel=guidePanel=null; groups=channels=programmes=null; guideChannel=null; actions.closed(); }
    private void start() { turn++; removeAllViews(); channelsPanel=guidePanel=null; groups=channels=programmes=null; setVisibility(VISIBLE); wake(); }
    @Override protected void onDetachedFromWindow() { removeCallbacks(leave); super.onDetachedFromWindow(); }

    /** Keys while a panel is open; everything the panel does not use is swallowed, so it never reaches the player behind it. */
    boolean key(KeyEvent event) {
        int code=event.getKeyCode(); boolean down=event.getAction()==KeyEvent.ACTION_DOWN;
        if(code==KeyEvent.KEYCODE_VOLUME_UP || code==KeyEvent.KEYCODE_VOLUME_DOWN || code==KeyEvent.KEYCODE_VOLUME_MUTE || code==KeyEvent.KEYCODE_HOME) return false;
        wake();
        switch(code) {
            case KeyEvent.KEYCODE_BACK: if(!down && !event.isCanceled()) { if(guidePanel!=null && channelsPanel!=null) leaveGuide(); else close(); } return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: if(down && event.getRepeatCount()==0) { if(guidePanel!=null) { if(channelsPanel!=null) leaveGuide(); else close(); } else if(groups!=null && channels.hasFocus()) { groups.requestFocus(); groups.setSelection(position(shownKey)); } } return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: if(down && event.getRepeatCount()==0 && guidePanel==null && groups!=null) { if(groups.hasFocus()) enter(groups.getSelectedItemPosition()); else { Channel channel=selected(); if(channel!=null) guide(channel); } } return true;
            case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_DPAD_DOWN: case KeyEvent.KEYCODE_PAGE_UP: case KeyEvent.KEYCODE_PAGE_DOWN: case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER: {
                ListView list=programmes!=null?programmes:guidePanel!=null?null:channels!=null && channels.hasFocus()?channels:groups; if(list!=null) list.dispatchKeyEvent(event); else if(guidePanel!=null && !down && (code==KeyEvent.KEYCODE_DPAD_CENTER || code==KeyEvent.KEYCODE_ENTER) && channelsPanel==null) close(); return true; }
            default: return true;
        }
    }
    private Channel selected() { int at=channels==null?-1:channels.getSelectedItemPosition(); return at>=0 && at<shown.size()?shown.get(at):null; }

    // Channels and bouquets
    void channels(Channel playing,String group,boolean onlyFavorites) {
        start(); current=playing; final int mine=turn; channelsPanel=column(); channelsPanel.setBackground(sheet()); channelsPanel.setPadding(dp(16)+inset,dp(25)+inset/2,dp(12),0); addView(channelsPanel,new LayoutParams(dp(580)+inset,-1,Gravity.START));
        LinearLayout head=new LinearLayout(getContext()); head.setGravity(Gravity.CENTER_VERTICAL); heading=text("Kanały",21,Ui.TEXT,true); head.addView(heading,new LinearLayout.LayoutParams(0,-2,1)); count=text("",13,Ui.SOFT,false); head.addView(count); channelsPanel.addView(head,new LinearLayout.LayoutParams(-1,dp(28)));
        note=text("Wczytywanie kanałów…",15,Ui.SOFT,false); note.setPadding(0,dp(24),0,0); channelsPanel.addView(note);
        worker.execute(() -> {
            List<Channel> all=new ArrayList<>(); Set<String> stars=new HashSet<>(); LinkedHashMap<String,Integer> counts=new LinkedHashMap<>();
            try { for(Channel channel:new LibraryStore(activity).loadSection("tv",stars)) if(channel.kind().equals("tv") && !channel.url().isEmpty() && !channel.separator()) all.add(channel); counts=BouquetOrder.counts(all,activity.getSharedPreferences("TvActivity",Activity.MODE_PRIVATE).getString("sort-tv","provider")); } catch(Exception unavailable) { /* The note below tells it. */ }
            List<Bouquet> rows=new ArrayList<>(); int saved=0; for(Channel channel:all) if(stars.contains(channel.url())) saved++; if(saved>0) rows.add(new Bouquet("★ Ulubione",FAVORITES,saved)); rows.add(new Bouquet("Cała oferta","",all.size())); for(Map.Entry<String,Integer> entry:counts.entrySet()) rows.add(new Bouquet(entry.getKey(),entry.getKey(),entry.getValue()));
            activity.runOnUiThread(() -> { if(mine!=turn || channelsPanel==null) return; if(all.isEmpty()) { note.setText("Lista kanałów jest pusta."); return; } pool=all; favorites=stars; bouquets=rows; fill(onlyFavorites?FAVORITES:group); });
        });
    }
    private List<Channel> rows(String key) { if(key.isEmpty()) return pool; List<Channel> rows=new ArrayList<>(); for(Channel channel:pool) if(key.equals(FAVORITES)?favorites.contains(channel.url()):key.equals(channel.group())) rows.add(channel); return rows; }
    private int position(String key) { for(int i=0;i<bouquets.size();i++) if(bouquets.get(i).key().equals(key)) return i; return 0; }
    private static int place(List<Channel> rows,Channel channel) { for(int i=0;i<rows.size();i++) if(rows.get(i).url().equals(channel.url())) return i; return -1; }
    private ListView list(int divider) {
        ListView list=new ListView(getContext()); list.setDivider(new ColorDrawable(0)); list.setDividerHeight(dp(divider)); list.setSelector(Look.cursorOver(getContext(),10)); list.setDrawSelectorOnTop(true); list.setVerticalScrollBarEnabled(false); list.setItemsCanFocus(false); list.setFocusable(true); list.setFocusableInTouchMode(true); list.setPadding(dp(4),dp(4),dp(4),dp(20)); list.setClipToPadding(false); return list;
    }
    private void fill(String wanted) {
        channelsPanel.removeView(note); LinearLayout body=new LinearLayout(getContext()); LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(-1,0,1); size.topMargin=dp(18); channelsPanel.addView(body,size);
        groups=list(3); body.addView(groups,new LinearLayout.LayoutParams(dp(202),-1)); channels=list(6); LinearLayout.LayoutParams channelsAt=new LinearLayout.LayoutParams(0,-1,1); channelsAt.leftMargin=dp(20); body.addView(channels,channelsAt);
        groups.setAdapter(new BaseAdapter() { public int getCount() { return bouquets.size(); } public Object getItem(int p) { return bouquets.get(p); } public long getItemId(int p) { return p; } public View getView(int p,View reused,ViewGroup parent) { return bouquet(bouquets.get(p),reused); } });
        channels.setAdapter(new BaseAdapter() { public int getCount() { return shown.size(); } public Object getItem(int p) { return shown.get(p); } public long getItemId(int p) { return p; } public View getView(int p,View reused,ViewGroup parent) { return channel(shown.get(p),reused); } });
        channels.setOnScrollListener(new AbsListView.OnScrollListener() { public void onScrollStateChanged(AbsListView view,int state) { scrolling=state!=SCROLL_STATE_IDLE; ask(); } public void onScroll(AbsListView view,int first,int visible,int total) { ask(); } });
        // The bouquet under the remote shows its channels as soon as the remote rests on it.
        groups.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() { public void onNothingSelected(AdapterView<?> parent) {} public void onItemSelected(AdapterView<?> parent,View view,int position,long id) { removeCallbacks(browse); if(groups!=null && groups.hasFocus() && !bouquets.get(position).key().equals(shownKey)) postDelayed(browse,250); } });
        groups.setOnItemClickListener((parent,view,position,id) -> enter(position)); channels.setOnItemClickListener((parent,view,position,id) -> choose(shown.get(position)));
        String start=wanted; if(place(rows(start),current)<0) { start=""; for(Channel channel:pool) if(channel.url().equals(current.url())) { start=channel.group(); break; } }
        show(start); groups.setSelection(position(start)); channels.requestFocus(); int at=Math.max(0,place(shown,current)); channels.setSelectionFromTop(at,dp(110)); channels.post(() -> { if(channels!=null && !channels.hasFocus() && !groups.hasFocus()) channels.requestFocus(); });
    }
    private final Runnable browse=() -> { if(groups==null || !groups.hasFocus() || guidePanel!=null) return; int position=groups.getSelectedItemPosition(); if(position>=0 && !bouquets.get(position).key().equals(shownKey)) show(bouquets.get(position).key()); };
    private void show(String key) {
        shownKey=key; shown=rows(key); Bouquet bouquet=bouquets.get(position(key)); heading.setText(key.equals(FAVORITES)?"Ulubione":bouquetName(bouquet.name())[1]); count.setText(Ui.counted(shown.size(),"kanał","kanały","kanałów"));
        ((BaseAdapter)channels.getAdapter()).notifyDataSetChanged(); ((BaseAdapter)groups.getAdapter()).notifyDataSetChanged(); channels.setSelectionFromTop(Math.max(0,place(shown,current)),dp(110)); ask();
    }
    private void enter(int position) { removeCallbacks(browse); if(position<0) return; if(!bouquets.get(position).key().equals(shownKey)) show(bouquets.get(position).key()); if(!shown.isEmpty()) { int at=Math.max(0,place(shown,current)); channels.requestFocus(); channels.setSelectionFromTop(at,dp(110)); } }
    private void choose(Channel channel) { String key=shownKey; List<Channel> rows=shown; close(); actions.tune(channel,rows,key.equals(FAVORITES)?"":key,key.equals(FAVORITES)); }
    /** "PL| FILMOWE" → {"PL","Filmowe"}. */
    static String[] bouquetName(String label) {
        java.util.regex.Matcher tagged=java.util.regex.Pattern.compile("^\\s*\\|?\\s*([A-Za-z0-9+]{2,5})\\s*\\|\\s*(.+)$").matcher(label); String tag="",name=label.trim(); if(tagged.matches()) { tag=tagged.group(1).toUpperCase(Locale.ROOT); name=tagged.group(2).trim(); }
        if(name.length()>3 && name.equals(name.toUpperCase(Locale.ROOT)) && !name.equals(name.toLowerCase(Locale.ROOT))) { StringBuilder out=new StringBuilder(); for(String word:name.split(" ")) { if(out.length()>0) out.append(' '); out.append(word.length()<=3 || word.matches(".*[0-9+(].*")?word:word.charAt(0)+word.substring(1).toLowerCase(new Locale("pl","PL"))); } name=out.toString(); } return new String[]{tag,name};
    }
    private View bouquet(Bouquet row,View reused) {
        LinearLayout view=(LinearLayout)reused; TextView tag,name,size;
        if(view==null) {
            view=new LinearLayout(getContext()); view.setGravity(Gravity.CENTER_VERTICAL); view.setPadding(dp(10),dp(5),dp(10),dp(5)); view.setMinimumHeight(dp(32)); view.setLayoutParams(new AbsListView.LayoutParams(-1,-2));
            tag=text("",9.5f,Ui.SOFT,true); tag.setGravity(Gravity.CENTER); tag.setPadding(dp(4),dp(2),dp(4),dp(2)); tag.setMinWidth(dp(21)); LinearLayout.LayoutParams at=new LinearLayout.LayoutParams(-2,-2); at.rightMargin=dp(8); view.addView(tag,at); name=text("",14,Ui.SOFT,false); name.setSingleLine(false); name.setMaxLines(2); view.addView(name,new LinearLayout.LayoutParams(0,-2,1)); size=text("",12,Ui.MUTED,false); size.setPadding(dp(8),0,0,0); view.addView(size);
        } else { tag=(TextView)view.getChildAt(0); name=(TextView)view.getChildAt(1); size=(TextView)view.getChildAt(2); }
        boolean active=row.key().equals(shownKey); int gold=Ui.TV_GOLD&0xFFFFFF; String[] parts=row.key().isEmpty() || row.key().equals(FAVORITES)?new String[]{"",row.name()}:bouquetName(row.name()); tag.setText(parts[0]); tag.setVisibility(parts[0].isEmpty()?GONE:VISIBLE); tag.setTextColor(active?Ui.TV_GOLD:Ui.SOFT); tag.setBackground(Ui.shape(getContext(),active?gold|0x33000000:0x1FFFFFFF,4,0));
        name.setText(parts[1]); name.setTextColor(active?Ui.TV_GOLD:Ui.SOFT); name.setTypeface(null,active?Typeface.BOLD:Typeface.NORMAL); size.setText(Ui.count(row.count())); size.setTextColor(active?Ui.TV_GOLD:Ui.MUTED); view.setBackground(active?Ui.shape(getContext(),gold|0x38000000,8,0):null); view.setContentDescription(row.name()); return view;
    }
    private final class Row { LinearLayout view; ImageView logo; TextView letters,name,mark,schedule,star; ProgressBar bar; Channel channel; boolean asked; }
    private View channel(Channel channel,View reused) {
        Row row; if(reused==null) {
            row=new Row(); row.view=new LinearLayout(getContext()); row.view.setTag(row); row.view.setGravity(Gravity.CENTER_VERTICAL); row.view.setPadding(dp(8),0,dp(11),0); row.view.setBackground(Ui.shape(getContext(),0x8C102034,8,0)); row.view.setLayoutParams(new AbsListView.LayoutParams(-1,dp(44)));
            FrameLayout box=new FrameLayout(getContext()); row.letters=text("",10,Ui.SOFT,true); row.letters.setSingleLine(false); row.letters.setMaxLines(2); row.letters.setGravity(Gravity.CENTER); box.addView(row.letters,new LayoutParams(-1,-1)); row.logo=new ImageView(getContext()); row.logo.setScaleType(ImageView.ScaleType.FIT_CENTER); box.addView(row.logo,new LayoutParams(-1,-1)); row.view.addView(box,new LinearLayout.LayoutParams(dp(50),dp(33)));
            LinearLayout copy=column(); copy.setPadding(dp(11),0,dp(6),0); LinearLayout head=new LinearLayout(getContext()); head.setGravity(Gravity.CENTER_VERTICAL); row.name=text("",14.5f,Ui.TEXT,true); head.addView(row.name,new LinearLayout.LayoutParams(-2,-2)); row.mark=text("",9,0xFFD5DDE0,true); row.mark.setPadding(dp(5),dp(2),dp(5),dp(2)); row.mark.setBackground(Ui.shape(getContext(),0x21FFFFFF,4,0)); LinearLayout.LayoutParams at=new LinearLayout.LayoutParams(-2,-2); at.leftMargin=dp(6); head.addView(row.mark,at); copy.addView(head,new LinearLayout.LayoutParams(-1,-2));
            row.schedule=text("",12,Ui.MUTED,false); row.schedule.setPadding(0,dp(3),0,dp(3)); copy.addView(row.schedule,new LinearLayout.LayoutParams(-1,-2)); row.bar=bar(); copy.addView(row.bar,new LinearLayout.LayoutParams(-1,dp(2))); row.view.addView(copy,new LinearLayout.LayoutParams(0,-2,1)); row.star=text("★",14,Ui.TV_GOLD,false); row.view.addView(row.star);
        } else row=(Row)reused.getTag();
        row.channel=channel; row.asked=false; String[] parts=NewestTitles.bare(channel.name()); String name=parts[1],quality=""; java.util.regex.Matcher end=java.util.regex.Pattern.compile("(?i)^(.*\\S)\\s+(4K|UHD|FHD|HD|SD|RAW|HEVC)$").matcher(name); if(end.matches()) { name=end.group(1); quality=end.group(2).toUpperCase(Locale.ROOT); }
        row.name.setText(name); row.name.setMaxWidth(dp(200)); row.name.setTextColor(channel.url().equals(current.url())?Ui.TV_GOLD:Ui.TEXT); row.mark.setText(quality); row.mark.setVisibility(quality.isEmpty()?GONE:VISIBLE); row.star.setVisibility(favorites.contains(channel.url())?VISIBLE:GONE); row.letters.setText(name); row.letters.setVisibility(channel.logo().isEmpty()?VISIBLE:INVISIBLE);
        ImageLoader.get(getContext()).load(channel.logo(),row.logo,dp(50),dp(33)); row.view.setContentDescription(channel.name()); schedule(row,GuideRepository.get(getContext()).peek(channel,false)); return row.view;
    }
    private static Guide.Program now(GuideRepository.Data data) { long time=System.currentTimeMillis()/1000; Guide.Program found=null; if(data!=null) for(Guide.Program program:data.programs()) if(program.current(time)) found=program; return found; }
    private void schedule(Row row,GuideRepository.Data data) {
        Guide.Program now=now(data); row.schedule.setText(now!=null?clock(now.start())+"–"+clock(now.end())+"  "+now.title():data==null?"":"Brak programu TV"); row.bar.setVisibility(now==null?INVISIBLE:VISIBLE);
        if(now!=null) row.bar.setProgress((int)Math.max(0,Math.min(1000,(System.currentTimeMillis()/1000-now.start())*1000/Math.max(1,now.end()-now.start()))));
    }
    /** Programme only for the rows on the screen, once the list rests. */
    private final Runnable asking=() -> { if(channels==null || scrolling) return; for(int i=0;i<channels.getChildCount();i++) if(channels.getChildAt(i).getTag() instanceof Row row && !row.asked) { final Channel channel=row.channel; row.asked=true; GuideRepository.get(getContext()).request(channel,false,data -> { if(row.channel==channel) schedule(row,data); }); } };
    private void ask() { removeCallbacks(asking); postDelayed(asking,180); }

    // Programme of one channel
    void guide(Channel channel) {
        if(channelsPanel==null) { start(); current=channel; } final int mine=++turn; guideChannel=channel; if(channels!=null) removeCallbacks(browse);
        guidePanel=column(); guidePanel.setBackground(sheet()); guidePanel.setPadding(dp(16),dp(22)+inset/2,dp(16)+inset,0); addView(guidePanel,new LayoutParams(dp(380)+inset,-1,Gravity.END)); wake();
        LinearLayout head=new LinearLayout(getContext()); head.setGravity(Gravity.CENTER_VERTICAL); if(!channel.logo().isEmpty()) { ImageView logo=new ImageView(getContext()); logo.setScaleType(ImageView.ScaleType.FIT_CENTER); LinearLayout.LayoutParams at=new LinearLayout.LayoutParams(dp(60),dp(38)); at.rightMargin=dp(14); head.addView(logo,at); ImageLoader.get(getContext()).load(channel.logo(),logo,dp(60),dp(38)); }
        LinearLayout names=column(); names.addView(text(NewestTitles.bare(channel.name())[1],20,Ui.TEXT,true)); TextView sub=text("Program TV",13,Ui.TV_GOLD,false); sub.setPadding(0,dp(4),0,0); names.addView(sub); head.addView(names,new LinearLayout.LayoutParams(0,-2,1)); guidePanel.addView(head,new LinearLayout.LayoutParams(-1,dp(44)));
        final TextView waiting=text("Pobieranie programu…",15,Ui.SOFT,false); waiting.setSingleLine(false); waiting.setPadding(0,dp(22),0,0); guidePanel.addView(waiting); setFocusableInTouchMode(true); if(channelsPanel==null) requestFocus();
        GuideRepository.get(getContext()).request(channel,true,data -> {
            if(mine!=turn || guidePanel==null) return; List<Guide.Program> rows=data.programs(); if(rows.isEmpty()) { waiting.setText("Dostawca nie podaje programu dla tego kanału."); return; } guidePanel.removeView(waiting); long time=System.currentTimeMillis()/1000; int at=rows.size()-1; for(int i=0;i<rows.size();i++) if(rows.get(i).end()>time) { at=i; break; }
            about=column(); about.setPadding(dp(13),dp(11),dp(13),dp(10)); about.setBackground(Ui.shape(getContext(),0x14FFFFFF,10,0)); LinearLayout.LayoutParams aboutAt=new LinearLayout.LayoutParams(-1,dp(164)); aboutAt.topMargin=dp(12); aboutAt.bottomMargin=dp(12); guidePanel.addView(about,aboutAt);
            programmes=list(4); guidePanel.addView(programmes,new LinearLayout.LayoutParams(-1,0,1)); programmes.setAdapter(new BaseAdapter() { public int getCount() { return rows.size(); } public Object getItem(int p) { return rows.get(p); } public long getItemId(int p) { return p; } public View getView(int p,View reused,ViewGroup parent) { return programme(rows.get(p),reused); } });
            programmes.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() { public void onNothingSelected(AdapterView<?> parent) {} public void onItemSelected(AdapterView<?> parent,View view,int position,long id) { describe(rows.get(position)); } });
            programmes.setOnItemClickListener((parent,view,position,id) -> watch(rows.get(position))); programmes.setSelectionFromTop(at,at>0?dp(22):0); describe(rows.get(at)); programmes.requestFocus();
        });
    }
    private void leaveGuide() { turn++; removeView(guidePanel); guidePanel=null; programmes=null; guideChannel=null; wake(); channels.requestFocus(); }
    private void watch(Guide.Program program) {
        long time=System.currentTimeMillis()/1000; Channel channel=guideChannel;
        if(program.replayable(channel,time)) { try { Channel archive=new Channel("Archiwum · "+program.title(),Guide.replay(channel,program,time),channel.group(),"","movie"); close(); actions.replay(archive); } catch(java.io.IOException unavailable) { Toast.makeText(getContext(),Ui.tr("Nie można przygotować archiwum tego kanału."),Toast.LENGTH_LONG).show(); } }
        else if(program.current(time)) { if(channelsPanel!=null) { Channel chosen=channel; leaveGuide(); choose(chosen); } else close(); }
    }
    private String day(long start) { LocalDate date=Instant.ofEpochSecond(start).atZone(ZoneId.systemDefault()).toLocalDate(),today=LocalDate.now(); return date.equals(today)?"":date.equals(today.plusDays(1))?"jutro":date.equals(today.minusDays(1))?"wczoraj":date.format(DateTimeFormatter.ofPattern("EEE d.MM",new Locale("pl","PL"))); }
    private void describe(Guide.Program p) {
        about.removeAllViews(); long time=System.currentTimeMillis()/1000; boolean live=p.current(time); String other=day(p.start()); List<String> when=new ArrayList<>(); if(live) when.add("Teraz"); else if(p.end()<=time) when.add("Zakończony"); if(!other.isEmpty()) when.add(other); else if(!live && p.start()>time) when.add("dzisiaj"); when.add(clock(p.start())+" – "+clock(p.end())); when.add(length(p.end()-p.start()));
        about.addView(text(String.join("  ·  ",when),12.5f,Ui.TV_GOLD,false)); TextView title=text(p.title(),17,Ui.TEXT,true); title.setSingleLine(false); title.setMaxLines(2); title.setPadding(0,dp(6),0,dp(6)); about.addView(title);
        if(live) { ProgressBar bar=bar(); bar.setProgress((int)((time-p.start())*1000/Math.max(1,p.end()-p.start()))); LinearLayout.LayoutParams at=new LinearLayout.LayoutParams(-1,dp(3)); at.bottomMargin=dp(7); about.addView(bar,at); }
        TextView plot=text(p.description().trim().isEmpty()?"Brak opisu programu.":p.description().trim(),13,Ui.SOFT,false); plot.setSingleLine(false); plot.setMaxLines(p.replayable(guideChannel,time)?3:4); plot.setLineSpacing(0,1.15f); about.addView(plot,new LinearLayout.LayoutParams(-1,0,1)); if(p.replayable(guideChannel,time)) about.addView(text("OK — oglądaj od początku",12.5f,Ui.TEXT,true));
    }
    private View programme(Guide.Program p,View reused) {
        LinearLayout view=(LinearLayout)reused; TextView start,other,title,tag; if(view==null) {
            view=new LinearLayout(getContext()); view.setGravity(Gravity.CENTER_VERTICAL); view.setPadding(dp(10),0,dp(10),0); view.setLayoutParams(new AbsListView.LayoutParams(-1,dp(34))); LinearLayout when=column(); when.setGravity(Gravity.CENTER_VERTICAL); start=text("",13.5f,Ui.TEXT,true); when.addView(start); other=text("",10,Ui.MUTED,false); when.addView(other); view.addView(when,new LinearLayout.LayoutParams(dp(58),-1)); title=text("",14,Ui.TEXT,false); view.addView(title,new LinearLayout.LayoutParams(0,-2,1)); tag=text("",11,Ui.TV_GOLD,true); tag.setPadding(dp(8),0,0,0); view.addView(tag);
        } else { LinearLayout when=(LinearLayout)view.getChildAt(0); start=(TextView)when.getChildAt(0); other=(TextView)when.getChildAt(1); title=(TextView)view.getChildAt(1); tag=(TextView)view.getChildAt(2); }
        long time=System.currentTimeMillis()/1000; boolean live=p.current(time),past=p.end()<=time; String day=day(p.start()); start.setText(clock(p.start())); other.setText(day); other.setVisibility(day.isEmpty()?GONE:VISIBLE); title.setText(p.title()); int color=past?0xFFA9BBCC:Ui.TEXT; start.setTextColor(color); title.setTextColor(color); title.setTypeface(null,live?Typeface.BOLD:Typeface.NORMAL); tag.setText(live?"TERAZ":p.replayable(guideChannel,time)?"↶":""); view.setBackground(Ui.shape(getContext(),live?0x24FFFFFF:0x0DFFFFFF,8,0)); view.setContentDescription(clock(p.start())+" "+p.title()); return view;
    }
}
