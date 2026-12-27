package pl.tvplayer;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

/** Full series detail page: artwork, provider synopsis, season selector and virtualized episodes. */
public final class SeriesActivity extends Activity {
    private record Cached(SeriesDetails details,long until) {}
    private static final Map<String,Cached> CACHE=new LinkedHashMap<>();
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final ExecutorService network=Executors.newSingleThreadExecutor();
    private final SourceClient client=new SourceClient();
    private final Set<String> favorites=new HashSet<>();
    private Channel source;
    private SeriesDetails details;
    private boolean television,loaded,favoritesReady;
    private List<SeriesDetails.Episode> allEpisodes=Collections.emptyList();
    private Map<String,WatchProgress.Entry> progressEntries=Collections.emptyMap();
    private Button seasonButton;
    private int selectedSeason;
    private ListView list;
    private LinearLayout header;
    private Button play,star,seasonStar;
    private SavedSeries saved;
    private TextView playHint;
    private BaseAdapter adapter;
    private List<SeriesDetails.Episode> episodes=Collections.emptyList();
    private SeriesDetails.Episode next;
    public static Intent intent(Context context,Channel channel,boolean tv) {
        return new Intent(context,SeriesActivity.class).putExtra("url",channel.url()).putExtra("name",channel.name()).putExtra("group",channel.group()).putExtra("logo",channel.logo()).putExtra("television",tv);
    }
    private boolean wideDetails() { return television && !AndroidLayout.portrait(this); }
    private int dp(int value) { return Ui.dp(this,value); }
    private LinearLayout column() { LinearLayout layout=new LinearLayout(this); layout.setOrientation(LinearLayout.VERTICAL); return layout; }
    private TextView text(String value,int size,int color) { return Ui.text(this,value,size,color); }
    private Button button(String label) {
        Button button=Ui.button(this,label); button.setTextSize(wideDetails()?15:16); if(television) { button.setMinHeight(dp(42)); button.setMinimumHeight(dp(42)); button.setPadding(dp(18),0,dp(18),0); } button.setFocusable(true); button.setFocusableInTouchMode(television);
        if(television) Ui.televisionButton(button,false);
        return button;
    }
    @Override protected void attachBaseContext(android.content.Context base) { super.attachBaseContext(base); android.content.res.Configuration scale=DisplaySettings.override(base); if(scale!=null) applyOverrideConfiguration(scale); }
    @Override public void onCreate(Bundle state) {
        DisplaySettings.apply(this);
        super.onCreate(state); String url=getIntent().getStringExtra("url"); if(url==null) { finish(); return; }
        television=getIntent().getBooleanExtra("television",false)||(getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_TYPE_MASK)==android.content.res.Configuration.UI_MODE_TYPE_TELEVISION;
        if(television) { setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR); getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,WindowManager.LayoutParams.FLAG_FULLSCREEN); }
        source=new Channel(getIntent().getStringExtra("name"),url,getIntent().getStringExtra("group"),"","series").withLogo(getIntent().getStringExtra("logo"));
        if(state!=null) selectedSeason=state.getInt("season",0);
        list=new ListView(this); list.setBackgroundColor(Ui.BG); list.setDivider(new ColorDrawable(Ui.BG)); list.setDividerHeight(dp(10)); list.setHeaderDividersEnabled(false); list.setFooterDividersEnabled(false); list.setItemsCanFocus(television); list.setClipToPadding(false); list.setVerticalScrollBarEnabled(false);
        if(television) { list.setDrawSelectorOnTop(true); GradientDrawable cursor=Ui.shape(this,0,12,0); /* every episode card draws its own focus frame */ list.setSelector(cursor); }
        list.setOnApplyWindowInsetsListener((view,insets) -> { view.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom()+dp(16)); return insets.consumeSystemWindowInsets(); });
        header=column(); list.addHeaderView(header,null,false);
        adapter=new BaseAdapter() {
            public int getCount() { return episodes.size(); } public Object getItem(int p) { return episodes.get(p); } public long getItemId(int p) { return p; }
            public View getView(int p,View reused,ViewGroup parent) { return episodeRow(episodes.get(p),reused); }
        };
        list.setAdapter(adapter); list.setOnItemClickListener((parent,v,index,id) -> { int row=index-list.getHeaderViewsCount(); if(row>=0&&row<episodes.size()) play(episodes.get(row)); });
        if(television) { FrameLayout page=new FrameLayout(this); page.setBackgroundColor(Ui.BG); page.addView(list,new FrameLayout.LayoutParams(-1,-1)); View bar=Ui.detailBar(this,"Seriale",this::finish); bar.setTag("android-series-detail-bar"); page.addView(bar,new FrameLayout.LayoutParams(-1,dp(52),Gravity.TOP)); AndroidLayout.insets(page); setContentView(page); Ui.localize(page); }
        else {
            FrameLayout page=new FrameLayout(this); page.setBackgroundColor(Ui.BG);
            page.setOnApplyWindowInsetsListener((v,insets) -> { v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom()); return insets.consumeSystemWindowInsets(); });
            list.setOnApplyWindowInsetsListener(null); list.setPadding(0,0,0,dp(16)); page.addView(list,new FrameLayout.LayoutParams(-1,-1)); page.addView(Ui.detailBar(this,"Seriale",this::finish),new FrameLayout.LayoutParams(-1,dp(52),Gravity.TOP)); setContentView(page);
        }
        loading(); load();
    }
    private Button back() { Button back=button("‹"); back.setTextSize(30); back.setContentDescription("Wróć do seriali"); back.setOnClickListener(v -> finish()); return back; }
    private void loading() { header.removeAllViews(); header.setPadding(dp(20),dp(wideDetails()?16:68),dp(20),dp(20)); if(television) header.addView(back(),new LinearLayout.LayoutParams(dp(48),dp(48))); TextView title=text(SeriesDetails.cleanSeriesTitle(source.name()),26,Ui.TEXT); title.setPadding(0,dp(28),0,dp(20)); header.addView(title); ProgressBar spinner=new ProgressBar(this); header.addView(spinner,new LinearLayout.LayoutParams(dp(44),dp(44))); header.addView(text("Wczytywanie serialu…",16,Ui.MUTED)); }
    private void load() {
        worker.execute(() -> { try { Set<String> saved=new LibraryStore(this).loadFavorites(); runOnUiThread(() -> { if(!isDestroyed()) { favorites.clear(); favorites.addAll(saved); favoritesReady=true; updateProgress(); adapter.notifyDataSetChanged(); } }); } catch(Exception ignored) {} });
        Cached cached; synchronized(CACHE) { cached=CACHE.get(source.url()); }
        final Cached memory=cached!=null && cached.until()>System.currentTimeMillis()?cached:null;
        network.execute(() -> {
            boolean shown=false;
            try {
                if(memory!=null) { applyDetails(memory.details()); return; }
                MetadataCache disk=new MetadataCache(this); MetadataCache.Hit<SeriesDetails> hit=wideDetails()?null:disk.read("series:"+source.url(),SeriesDetails.class);
                if(hit!=null && hit.value().seasons()!=null) { applyDetails(hit.value()); shown=true; if(hit.fresh()) { remember(hit.value()); return; } }
                SeriesDetails result=client.seriesDetails(source); remember(result);
                if(!television) disk.write("series:"+source.url(),result); applyDetails(result);
            } catch(Exception e) { if(shown) return; runOnUiThread(() -> { if(isDestroyed()) return; header.removeAllViews(); header.setPadding(dp(20),dp(wideDetails()?16:68),dp(20),dp(20)); if(television) header.addView(back(),new LinearLayout.LayoutParams(dp(48),dp(48))); TextView title=text(SeriesDetails.cleanSeriesTitle(source.name()),26,Ui.TEXT); title.setPadding(0,dp(24),0,dp(20)); header.addView(title); header.addView(text("Nie udało się pobrać danych serialu. Sprawdź połączenie i dostępność odcinków.",16,Ui.MUTED)); Button retry=button("Spróbuj ponownie"); retry.setOnClickListener(v -> { loading(); load(); }); header.addView(retry); }); }
        });
    }
    private void remember(SeriesDetails value) { synchronized(CACHE) { CACHE.put(source.url(),new Cached(value,System.currentTimeMillis()+900000)); while(CACHE.size()>20) CACHE.remove(CACHE.keySet().iterator().next()); } }
    private void applyDetails(SeriesDetails value) {
        List<SeriesDetails.Episode> items=value.allEpisodes(); Map<String,WatchProgress.Entry> progress=WatchProgress.readEntries(this,items);
        runOnUiThread(() -> { if(isDestroyed()) return; int first=list.getFirstVisiblePosition(),top=list.getChildAt(0)==null?0:list.getChildAt(0).getTop(); boolean preserve=loaded; details=value; saved=SavedSeries.of(source.url(),value); allEpisodes=items; progressEntries=progress; loaded=true; render(); if(preserve) list.setSelectionFromTop(first,top); });
    }
    private void selectSeason(int index) {
        if(details==null || index==selectedSeason || index<0 || index>=details.seasons().size()) return;
        int first=list.getFirstVisiblePosition(),top=list.getChildAt(0)==null?0:list.getChildAt(0).getTop(); selectedSeason=index; episodes=details.seasons().get(index).episodes();
        if(seasonButton!=null) seasonButton.setText(details.seasons().get(index).title()+"  ▾");
        adapter.notifyDataSetChanged(); updateProgress(); list.setSelectionFromTop(Math.min(first,episodes.size()),top);
    }
    private void render() {
        boolean wide=wideDetails();
        View bar=getWindow().getDecorView().findViewWithTag("android-series-detail-bar"); if(bar!=null) bar.setVisibility(AndroidLayout.portrait(this)?View.VISIBLE:View.GONE);
        header.removeAllViews(); header.setPadding(0,0,0,0); if(!wide && details.cover().isEmpty() && details.backdrop().isEmpty()) header.addView(new View(this),new LinearLayout.LayoutParams(-1,dp(52)));
        FrameLayout hero=new FrameLayout(this); hero.setBackgroundColor(Ui.SURFACE); int heroHeight=wide?Math.max(dp(410),Math.min(getResources().getDisplayMetrics().heightPixels-dp(120),Math.min(dp(230),getResources().getDisplayMetrics().widthPixels/5)*3/2+dp(64))):Math.min(dp(260),Math.max(dp(160),getResources().getDisplayMetrics().widthPixels*9/16)); hero.setMinimumHeight(heroHeight);
        ImageView artwork=new ImageView(this); artwork.setScaleType(details.backdrop().isEmpty()&&!wide?ImageView.ScaleType.FIT_CENTER:ImageView.ScaleType.CENTER_CROP); if(wide) { artwork.setAlpha(details.backdrop().isEmpty()?.18f:.35f); hero.setBackgroundColor(Ui.BG); } hero.addView(artwork,new FrameLayout.LayoutParams(-1,-1));
        ImageLoader.get(this).load(details.backdrop().isEmpty()?details.cover():details.backdrop(),artwork,getResources().getDisplayMetrics().widthPixels,heroHeight);
        View scrim=new View(this); scrim.setBackground(new GradientDrawable(wide?GradientDrawable.Orientation.LEFT_RIGHT:GradientDrawable.Orientation.TOP_BOTTOM,wide?new int[]{0xF20A0E10,0xCC0A0E10,0x8C0A0E10}:new int[]{0x660A0E10,0x110A0E10,Ui.BG})); hero.addView(scrim,new FrameLayout.LayoutParams(-1,-1)); if(wide) { View fade=new View(this); fade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0x000A0E10,Ui.BG})); hero.addView(fade,new FrameLayout.LayoutParams(-1,dp(110),Gravity.BOTTOM)); }
        LinearLayout copy=column(); copy.setPadding(wide?dp(36):dp(18),0,dp(wide?0:18),dp(wide?0:18));
        TextView name=text(details.title(),wide?28:26,Ui.TEXT); name.setTypeface(null,Typeface.BOLD); name.setMaxLines(wide?2:3); copy.addView(name);
        List<String> meta=new ArrayList<>(); if(!details.year().isEmpty()) meta.add(details.year()); if(!details.rating().isEmpty()&&!details.rating().equals("0")) meta.add("★ "+MovieActivity.rating(details.rating())); if(!details.seasons().isEmpty()) meta.add(details.seasons().size()==1?"1 sezon":details.seasons().size()+((details.seasons().size()%10>=2 && details.seasons().size()%10<=4 && (details.seasons().size()%100<12 || details.seasons().size()%100>14))?" sezony":" sezonów"));
        if(!meta.isEmpty()) { TextView info=text(android.text.TextUtils.join("   ·   ",meta),wide?17:14,wide?Ui.TV_GOLD:Ui.MUTED); info.setPadding(0,dp(10),0,dp(4)); copy.addView(info); }
        LinearLayout actions=new LinearLayout(this); actions.setPadding(0,dp(14),0,dp(10));
        play=button("▶  Odtwórz"); Ui.televisionButton(play,true); play.setContentDescription("Odtwórz serial"); play.setOnClickListener(v -> { if(next!=null) play(next); });
        LinearLayout.LayoutParams primary=wide?new LinearLayout.LayoutParams(dp(196),dp(44)):new LinearLayout.LayoutParams(0,dp(52),1); primary.rightMargin=dp(wide?12:10); actions.addView(play,primary);
        star=button("+  Moja lista"); star.setTextSize(wide?15:14); star.setOnClickListener(v -> toggleFavorite()); actions.addView(star,new LinearLayout.LayoutParams(dp(wide?176:126),dp(wide?44:52))); copy.addView(actions);
        playHint=text("",wide?15:13,Ui.MUTED); copy.addView(playHint);
        TextView synopsis=text(details.overview().isEmpty()?"Opis nie został udostępniony przez dostawcę.":details.overview(),wide?18:15,Ui.TEXT); synopsis.setMaxLines(wide?4:4); synopsis.setEllipsize(TextUtils.TruncateAt.END); synopsis.setLineSpacing(dp(3),1); synopsis.setPadding(0,dp(14),0,0); copy.addView(synopsis);
        if(!details.overview().isEmpty()) { synopsis.setContentDescription("Opis serialu. Wybierz, aby przeczytać całość."); synopsis.setOnClickListener(v -> new Ui.Dialog(this).setTitle(details.title()).setMessage(details.overview()).setPositiveButton("Zamknij",null).show()); }
        if(!details.genre().isEmpty()) { TextView genre=text(details.genre(),wide?15:13,Ui.MUTED); genre.setPadding(0,dp(12),0,0); copy.addView(genre); }
        if(wide) {
            // Same order as film details: facts, genre, synopsis, then the actions and where playback resumes.
            if(actions.getParent()==copy) { copy.removeView(actions); copy.removeView(playHint); actions.setPadding(0,dp(16),0,dp(6)); copy.addView(actions); copy.addView(playHint); }
        }
        if(wide) {
            // Same symmetric layout as film details: poster on the left, one readable column on the right, both vertically centred.
            int posterWidth=Math.min(dp(230),getResources().getDisplayMetrics().widthPixels/5);
            LinearLayout layout=new LinearLayout(this); layout.setGravity(Gravity.CENTER_VERTICAL); layout.setPadding(dp(48),dp(40),dp(48),dp(24));
            FrameLayout poster=new FrameLayout(this); poster.setBackground(Ui.shape(this,Ui.TV_CARD,18,0x33FFFFFF)); poster.setClipToOutline(true);
            ImageView cover=new ImageView(this); cover.setScaleType(ImageView.ScaleType.CENTER_CROP); poster.addView(cover,new FrameLayout.LayoutParams(-1,-1)); ImageLoader.get(this).load(details.cover().isEmpty()?source.logo():details.cover(),cover,posterWidth,posterWidth*3/2);
            layout.addView(poster,new LinearLayout.LayoutParams(posterWidth,posterWidth*3/2)); layout.addView(copy,new LinearLayout.LayoutParams(0,-2,1)); hero.addView(layout,new FrameLayout.LayoutParams(-1,-1));
        }
        if(wide || !details.cover().isEmpty() || !details.backdrop().isEmpty()) header.addView(hero,new LinearLayout.LayoutParams(-1,heroHeight)); if(!wide) header.addView(copy);
        Button back=back(); back.setVisibility(View.GONE); /* Back key on TV, system back on phones */ FrameLayout.LayoutParams backSize=new FrameLayout.LayoutParams(dp(48),dp(48),Gravity.TOP|Gravity.LEFT); backSize.leftMargin=dp(wide?26:14); backSize.topMargin=dp(12); hero.addView(back,backSize);
        TextView brand=text(Ui.BRAND,12,Ui.ACCENT); brand.setVisibility(View.GONE); brand.setTypeface(null,Typeface.BOLD); FrameLayout.LayoutParams brandSize=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.RIGHT); brandSize.rightMargin=dp(18); brandSize.topMargin=dp(26); hero.addView(brand,brandSize);
        LinearLayout seasonBar=new LinearLayout(this); seasonBar.setPadding(dp(wide?48:18),dp(16),dp(wide?48:18),dp(8)); seasonBar.setGravity(Gravity.CENTER_VERTICAL);
        TextView label=text("Odcinki",wide?24:20,Ui.TEXT); label.setTypeface(null,Typeface.BOLD); seasonBar.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        seasonButton=null; seasonStar=null;
        if(details.seasons().size()>1) {
            seasonStar=button("☆"); seasonStar.setTextColor(Ui.TEXT); seasonStar.setPadding(dp(8),0,dp(8),0); seasonStar.setBackground(Look.states(Look.frame(this,24,0x33FFFFFF),Ui.shape(this,0x4DFFFFFF,24,0),Look.glass(this,24))); seasonStar.setOnClickListener(v -> favoriteSeason());
            LinearLayout.LayoutParams starSize=new LinearLayout.LayoutParams(dp(wideDetails()?190:48),dp(48)); starSize.rightMargin=dp(10); seasonBar.addView(seasonStar,starSize);
        }
        if(!details.seasons().isEmpty()) {
            selectedSeason=Math.max(0,Math.min(selectedSeason,details.seasons().size()-1));
            if(!wide) {
                if(details.seasons().size()==1) {
                    TextView only=text(details.seasons().get(0).title(),16,Ui.MUTED); only.setGravity(Gravity.CENTER); only.setPadding(dp(14),0,dp(14),0); only.setBackground(Look.glass(this,24)); only.setContentDescription(only.getText()+", jedyny sezon"); seasonBar.addView(only,new LinearLayout.LayoutParams(dp(148),dp(48)));
                } else {
                    seasonButton=button(details.seasons().get(selectedSeason).title()+"  ▾"); seasonButton.setTextColor(Ui.TEXT); seasonButton.setBackground(Look.states(Look.frame(this,24,0x33FFFFFF),Ui.shape(this,0x4DFFFFFF,24,0),Look.glass(this,24))); seasonButton.setContentDescription("Wybierz sezon"); seasonBar.addView(seasonButton,new LinearLayout.LayoutParams(dp(148),dp(48)));
                    seasonButton.setOnClickListener(v -> { String[] names=new String[details.seasons().size()]; for(int i=0;i<names.length;i++) names[i]=details.seasons().get(i).title(); new Ui.Dialog(this).setTitle("Wybierz sezon").setSingleChoiceItems(names,selectedSeason,(dialog,index) -> { selectSeason(index); dialog.dismiss(); }).setNegativeButton("Zamknij",null).show(); });
                }
            } else {
            Spinner seasons=new Spinner(this,wide?Spinner.MODE_DIALOG:Spinner.MODE_DROPDOWN); seasons.setPrompt("Wybierz sezon"); seasons.setFocusable(true); seasons.setFocusableInTouchMode(wide); seasons.setContentDescription("Wybierz sezon"); seasons.setBackground(Look.states(Look.frame(this,24,0x33FFFFFF),Ui.shape(this,0x4DFFFFFF,24,0),Look.glass(this,24)));
            List<String> names=new ArrayList<>(); for(SeriesDetails.Season season:details.seasons()) names.add(season.title());
            ArrayAdapter<String> choices=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,names) {
                @Override public View getView(int p,View reused,ViewGroup parent) { TextView view=(TextView)super.getView(p,reused,parent); view.setText(names.get(p)+"  ▾"); view.setTextColor(Ui.TEXT); view.setTextSize(wide?18:16); view.setGravity(Gravity.CENTER); view.setPadding(dp(14),dp(8),dp(14),dp(8)); return view; }
                @Override public View getDropDownView(int p,View reused,ViewGroup parent) { TextView view=(TextView)super.getDropDownView(p,reused,parent); view.setTextColor(Ui.TEXT); view.setTextSize(18); view.setBackgroundColor(Ui.SURFACE_HIGH); view.setPadding(dp(16),dp(12),dp(16),dp(12)); return view; }
            }; choices.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); seasons.setAdapter(choices); seasonBar.addView(seasons,new LinearLayout.LayoutParams(dp(wide?180:148),dp(48))); selectedSeason=Math.min(selectedSeason,details.seasons().size()-1); seasons.setSelection(selectedSeason);
            seasons.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() { public void onNothingSelected(AdapterView<?> parent) {} public void onItemSelected(AdapterView<?> parent,View view,int position,long id) { selectedSeason=position; episodes=details.seasons().get(position).episodes(); adapter.notifyDataSetChanged(); updateProgress(); } });
            }
            episodes=details.seasons().get(selectedSeason).episodes();
        } else { episodes=Collections.emptyList(); }
        header.addView(seasonBar);
        if(wideDetails() && !details.seasons().isEmpty()) { TextView hint=text("Przytrzymaj OK na odcinku, aby dodać go do Mojej listy",13,Ui.MUTED); hint.setPadding(dp(48),0,dp(48),dp(10)); header.addView(hint); }
        if(episodes.isEmpty()) { TextView empty=text("Dostawca nie udostępnił odcinków tego serialu.",16,Ui.MUTED); empty.setPadding(dp(18),dp(16),dp(18),dp(24)); header.addView(empty); }
        adapter.notifyDataSetChanged(); updateProgress(); if(wide && next!=null) play.post(() -> play.requestFocus());
    }
    private void updateProgress() {
        if(details==null || play==null) return; next=WatchProgress.next(allEpisodes,progressEntries);
        WatchProgress.Entry current=next==null?new WatchProgress.Entry(0,0,0,false):entry(next); boolean continuing=next!=null && current.position()>=5000 && !current.completed();
        play.setText(continuing?"▶  Kontynuuj":"▶  Odtwórz"); play.setEnabled(next!=null); playHint.setText(next==null?"":"Sezon "+next.season()+" · Odcinek "+next.number()+(fallbackTitle(next)?"":" · "+next.title())); star.setEnabled(favoritesReady); star.setText(favorites.contains(source.url())?"✓  Moja lista":"+  Moja lista"); star.setContentDescription(favorites.contains(source.url())?"Usuń cały serial z Mojej listy":"Dodaj cały serial do Mojej listy");
        if(seasonStar!=null) {
            boolean on=saved.season(favorites,season()); seasonStar.setEnabled(favoritesReady); seasonStar.setTextColor(on?Ui.STAR:Ui.TEXT); seasonStar.setTextSize(wideDetails()?15:20);
            seasonStar.setText(!wideDetails()?(on?"★":"☆"):on?"★  Sezon na liście":"☆  Dodaj sezon"); seasonStar.setContentDescription(on?"Usuń sezon z Mojej listy":"Dodaj cały sezon do Mojej listy");
        }
    }
    private WatchProgress.Entry entry(SeriesDetails.Episode episode) { return progressEntries.getOrDefault(episode.channel().url(),new WatchProgress.Entry(0,0,0,false)); }
    private boolean fallbackTitle(SeriesDetails.Episode episode) { return episode.title().equalsIgnoreCase("Odcinek "+episode.number()); }
    private static final class EpisodeRow {
        LinearLayout row; ImageView image; ProgressBar progress; TextView name,metadata,plot,star; SeriesDetails.Episode bound; boolean wide;
    }
    private View episodeRow(SeriesDetails.Episode episode,View reused) {
        EpisodeRow holder;
        // After a rotation the list still offers rows built for the other orientation: build matching ones instead of mixing sizes.
        if(reused!=null && reused.getTag() instanceof EpisodeRow && ((EpisodeRow)reused.getTag()).wide==wideDetails()) holder=(EpisodeRow)reused.getTag();
        else {
            holder=new EpisodeRow(); holder.wide=wideDetails(); holder.row=new LinearLayout(this); holder.row.setGravity(Gravity.CENTER_VERTICAL); holder.row.setPadding(dp(wideDetails()?48:18),dp(10),dp(wideDetails()?48:18),dp(10)); holder.row.setMinimumHeight(dp(wideDetails()?146:96)); int edge=dp(wideDetails()?36:10); holder.row.setBackground(new android.graphics.drawable.InsetDrawable(Look.states(Look.frame(this,18,0x33FFFFFF),Ui.shape(this,0x3DFFFFFF,18,0),Ui.shape(this,0x0FFFFFFF,18,0x1AFFFFFF)),edge,0,edge,0)); holder.row.setPadding(dp(wideDetails()?48:20),dp(wideDetails()?12:10),dp(wideDetails()?52:20),dp(wideDetails()?12:10)); holder.row.setFocusable(television); holder.row.setFocusableInTouchMode(television); holder.row.setClickable(true); holder.row.setTag(holder);
            FrameLayout thumb=new FrameLayout(this); thumb.setBackground(Ui.shape(this,Ui.SURFACE_HIGH,12,0)); thumb.setClipToOutline(true); int width=dp(wideDetails()?220:128),height=width*9/16;
            holder.image=new ImageView(this); thumb.addView(holder.image,new FrameLayout.LayoutParams(-1,-1)); ImageView icon=new ImageView(this); icon.setScaleType(ImageView.ScaleType.CENTER); icon.setImageDrawable(new Look.Play(dp(wideDetails()?40:32),0xB3070B0D,Ui.TEXT)); thumb.addView(icon,new FrameLayout.LayoutParams(-1,-1));
            holder.progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal); holder.progress.setMax(1000); holder.progress.setProgressTintList(ColorStateList.valueOf(Ui.TV_GOLD)); thumb.addView(holder.progress,new FrameLayout.LayoutParams(-1,dp(4),Gravity.BOTTOM)); holder.row.addView(thumb,new LinearLayout.LayoutParams(width,height));
            LinearLayout copy=column(); copy.setPadding(dp(14),0,0,0); holder.name=text("",wideDetails()?21:16,Ui.TEXT); holder.name.setTypeface(null,Typeface.BOLD); holder.name.setMaxLines(2); holder.name.setEllipsize(TextUtils.TruncateAt.END); copy.addView(holder.name);
            holder.metadata=text("",wideDetails()?16:12,Ui.MUTED); holder.metadata.setPadding(0,dp(5),0,0); copy.addView(holder.metadata);
            holder.plot=text("",wideDetails()?16:13,Ui.MUTED); holder.plot.setMaxLines(3); holder.plot.setEllipsize(TextUtils.TruncateAt.END); holder.plot.setPadding(0,dp(7),0,0); copy.addView(holder.plot); holder.row.addView(copy,new LinearLayout.LayoutParams(0,-2,1));
            final EpisodeRow target=holder; holder.row.setOnClickListener(v -> { if(target.bound!=null) play(target.bound); });
            // Touch: the star itself. Remote: hold OK or press Menu on the row, so moving through the list stays one press per episode.
            holder.star=text("☆",24,Ui.MUTED); holder.star.setGravity(Gravity.CENTER); holder.star.setFocusable(false); holder.star.setOnClickListener(v -> { if(target.bound!=null) favoriteEpisode(target.bound); }); holder.row.addView(holder.star,new LinearLayout.LayoutParams(dp(48),dp(56)));
            holder.row.setOnLongClickListener(v -> { if(target.bound!=null) episodeOptions(target.bound); return true; });
        }
        boolean listed=favoritesReady && saved.episode(favorites,part(episode)); holder.star.setText(listed?"★":"☆"); holder.star.setTextColor(listed?Ui.STAR:Ui.MUTED); holder.star.setContentDescription(listed?"Usuń odcinek z Mojej listy":"Dodaj odcinek do Mojej listy");
        holder.bound=episode; holder.row.setContentDescription(fallbackTitle(episode)?episode.title():"Odcinek "+episode.number()+": "+episode.title()); holder.name.setText(fallbackTitle(episode)?episode.title():episode.number()+". "+episode.title());
        holder.image.setScaleType(episode.image().isEmpty()?ImageView.ScaleType.FIT_CENTER:ImageView.ScaleType.CENTER_CROP); int width=dp(wideDetails()?220:128); ImageLoader.get(this).load(episode.image().isEmpty()?details.cover():episode.image(),holder.image,width,width*9/16);
        WatchProgress.Entry progress=entry(episode); boolean watched=progress.duration()>0 && (progress.position()>0 || progress.completed()); holder.progress.setVisibility(watched?View.VISIBLE:View.GONE); holder.progress.setProgress(watched?(progress.completed()?1000:(int)Math.min(1000,progress.position()*1000/progress.duration())):0);
        String metadata=episode.durationSeconds()>0?Math.max(1,(episode.durationSeconds()+59)/60)+" min":""; if(progress.completed()) metadata+=(metadata.isEmpty()?"":" · ")+"Obejrzano"; else if(progress.position()>5000) metadata+=(metadata.isEmpty()?"":" · ")+"W trakcie";
        holder.metadata.setText(metadata); holder.metadata.setVisibility(metadata.isEmpty()?View.GONE:View.VISIBLE); holder.plot.setText(episode.overview()); holder.plot.setVisibility(episode.overview().isEmpty()?View.GONE:View.VISIBLE); return holder.row;
    }
    private void play(SeriesDetails.Episode episode) { Channel channel=episode.channel(); startActivity(new Intent(this,PlayerActivity.class).putExtra("url",channel.url()).putExtra("name",channel.name()).putExtra("kind","episode").putExtra("television",television)
        .putExtra("episodes_session",EpisodeQueue.remember(EpisodeQueue.channels(allEpisodes))).putExtra("episodes_series",source.url())); }
    private int season() { return details.seasons().get(Math.max(0,Math.min(selectedSeason,details.seasons().size()-1))).number(); }
    private SavedSeries.Part part(SeriesDetails.Episode episode) { return new SavedSeries.Part(episode.season(),SavedSeries.key(source.url(),episode.season(),episode.channel().url())); }
    private void favoriteSeason() { if(!favoritesReady || saved==null) return; boolean on=saved.toggleSeason(favorites,season()); favoritesChanged(on?"Dodano cały sezon do Mojej listy":"Usunięto sezon z Mojej listy"); }
    private void favoriteEpisode(SeriesDetails.Episode episode) { if(!favoritesReady || saved==null) return; boolean on=saved.toggleEpisode(favorites,part(episode)); favoritesChanged(on?"Dodano odcinek do Mojej listy":"Usunięto odcinek z Mojej listy"); }
    private void episodeOptions(SeriesDetails.Episode episode) {
        if(!favoritesReady || saved==null) return; List<String> actions=new ArrayList<>(); actions.add("Odtwórz"); actions.add(saved.episode(favorites,part(episode))?"Usuń odcinek z Mojej listy":"Dodaj odcinek do Mojej listy");
        if(details.seasons().size()>1) actions.add(saved.season(favorites,season())?"Usuń sezon z Mojej listy":"Dodaj cały sezon do Mojej listy"); actions.add(saved.whole(favorites)?"Usuń cały serial z Mojej listy":"Dodaj cały serial do Mojej listy");
        new Ui.Dialog(this).setTitle(EpisodeQueue.label(episode.channel().name())).setItems(actions.toArray(new String[0]),(dialog,index) -> { String action=actions.get(index); if(index==0) play(episode); else if(action.contains("odcinek")) favoriteEpisode(episode); else if(action.contains("sezon")) favoriteSeason(); else toggleFavorite(); }).setNegativeButton("Zamknij",null).show();
    }
    @Override public boolean onKeyUp(int code,KeyEvent event) {
        View focused=getCurrentFocus(); if(code==KeyEvent.KEYCODE_MENU && focused!=null && focused.getTag() instanceof EpisodeRow && ((EpisodeRow)focused.getTag()).bound!=null) { episodeOptions(((EpisodeRow)focused.getTag()).bound); return true; }
        return super.onKeyUp(code,event);
    }
    private void toggleFavorite() { if(!favoritesReady || saved==null) return; boolean on=saved.toggleSeries(favorites); favoritesChanged(on?"Dodano cały serial do Mojej listy":"Usunięto serial z Mojej listy"); }
    private void favoritesChanged(String note) { updateProgress(); adapter.notifyDataSetChanged(); Toast.makeText(this,Ui.tr(note),Toast.LENGTH_SHORT).show(); Set<String> list=new HashSet<>(favorites); LibraryStore.favoritesChanged(list); worker.execute(() -> { try { new LibraryStore(this).saveFavorites(list); } catch(Exception e) { runOnUiThread(() -> { if(!isDestroyed()) Toast.makeText(this,"Nie udało się zapisać Mojej listy.",Toast.LENGTH_SHORT).show(); }); } }); }
    @Override protected void onResume() { super.onResume(); if(loaded) { final SeriesDetails current=details; final List<SeriesDetails.Episode> items=allEpisodes; worker.execute(() -> { Map<String,WatchProgress.Entry> latest=WatchProgress.readEntries(this,items); runOnUiThread(() -> { if(!isDestroyed() && details==current) { progressEntries=latest; updateProgress(); adapter.notifyDataSetChanged(); } }); }); } }
    @Override public void onConfigurationChanged(android.content.res.Configuration config) { super.onConfigurationChanged(config); if(details!=null) render(); }
    @Override protected void onDestroy() { client.cancelSeriesRequest(); network.shutdownNow(); worker.shutdown(); super.onDestroy(); }
    @Override protected void onSaveInstanceState(Bundle state) { state.putInt("season",selectedSeason); super.onSaveInstanceState(state); }
}

