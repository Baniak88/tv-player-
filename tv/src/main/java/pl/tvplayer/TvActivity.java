package pl.tvplayer;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.os.Bundle;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

/** Landscape, remote-first shell shared by Fire OS and Android TV. */
public final class TvActivity extends Activity {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final SourceClient source=new SourceClient();
    private final Set<String> favorites=new HashSet<>();
    private final Map<String,List<Channel>> catalogs=new ConcurrentHashMap<>();
    private final Map<String,TvCatalog.Catalog> preparedCatalogs=new ConcurrentHashMap<>();
    /** Background preparation of films, series and channels so opening a section is instant. */
    private final ExecutorService prefetcher=Executors.newSingleThreadExecutor(task -> { Thread thread=new Thread(task,"tv-library-prefetch"); thread.setPriority(Thread.MIN_PRIORITY); return thread; });
    private final Map<String,Object> sectionLocks=new ConcurrentHashMap<>();
    private volatile boolean panelSeriesChecked;
    private volatile boolean prefetched;
    private final ExecutorService sourceWorker=Executors.newSingleThreadExecutor();
    private volatile int sourceEpoch;
    private boolean refreshing;
    private int quietRetries;
    private LivePreview livePreview;
    private String fullscreenToken;
    private static final int LIVE_FULLSCREEN=86;
    private List<Channel> items=new ArrayList<>(),shown=new ArrayList<>();
    private List<String> groups=new ArrayList<>();
    private Map<String,List<Channel>> seriesFolders=Collections.emptyMap();
    private List<Channel> seriesRootItems;
    private String seriesParentGroup="",seriesParentQuery="",seriesFolderUrl="";
    private boolean seriesParentFavorites;
    private String section="tv",group="",query="",seriesTitle="";
    private boolean home=true,onlyFavorites,busy,loadingAccount;
    private TvAccountStore.Account account;
    private TvPhoneSetup phoneSetup;
    private LinearLayout page,body;
    private TextView status,heading,selectionInfo;
    private BackdropView backdrop;
    private HeroBanner hero;
    private List<Channel> countsSource; private String countsMode=""; private Map<String,Integer> countsCache=Collections.emptyMap();
    private LinearLayout header;
    private Button[] navigationTabs;
    private ListView bouquets,list,rail;
    private GridView posters;
    private BaseAdapter rows,covers;
    private TvShelfView shelves;
    private TextView emptyState;
    private boolean catalogGrid,rebinding,catalogReady;
    private TvBrowseState pendingLocation,parentLocation;
    private TvBrowseState pausedLocation;
    private TvBrowseState homeRecovery;
    /** Start page contents, prepared in the background and shown part by part. */
    private TvShowcase showcase; private TvFacts facts; private FrameLayout root; private TvSideRail menu;
    private NewestTitles.Result newMovies,newSeries; private List<Channel> stations=Collections.emptyList(),unfinished=Collections.emptyList(); private Map<String,LibraryStore.Watched> watched=Collections.emptyMap();
    private final ExecutorService homeWorker=Executors.newSingleThreadExecutor(task -> { Thread thread=new Thread(task,"tv-home"); thread.setPriority(Thread.NORM_PRIORITY-1); return thread; });
    private boolean homeReady;
    private int homeRequest;
    private final com.google.gson.Gson json=new com.google.gson.Gson();
    private static final int TV_BG=Ui.BG,TV_BLUE=Ui.ACCENT;
    private int generation;
    private final android.os.Handler ui=new android.os.Handler(android.os.Looper.getMainLooper());
    private boolean scrolling;
    private volatile boolean foreground;
    private final Runnable guideRows=this::loadVisibleGuides;
    /** A shared XMLTV feed finished downloading: ask again for rows that showed no programme. */
    private final Runnable guideFeedReady=() -> {
        if(list==null) return;
        for(int i=0;i<list.getChildCount();i++) if(list.getChildAt(i).getTag() instanceof ChannelRow row) row.requested=false;
        scheduleGuides();
    };
    private static final class ChannelRow {
        LinearLayout view; ImageView logo; TextView number,name,badges,epg,star; ProgressBar progress; Channel channel; boolean requested; Boolean tinted;
        TextView initials;
    }
    private static final class Poster {
        LinearLayout view; FrameLayout artwork; ImageView image; TextView name,placeholder,badge;
    }
    private void scheduleGuides() {
        ui.removeCallbacks(guideRows);
        if(foreground && !scrolling && !home) ui.postDelayed(guideRows,200);
    }
    private void loadVisibleGuides() {
        if(home || list==null || !list.isShown() || scrolling) return;
        for(int i=0;i<list.getChildCount();i++) {
            Object tag=list.getChildAt(i).getTag();
            if(!(tag instanceof ChannelRow row) || row.requested || !row.channel.kind().equals("tv")) continue;
            Channel channel=row.channel; row.requested=true;
            GuideRepository.get(this).request(channel,false,data -> {
                if(row.channel==channel && row.view.isShown()) showGuide(row,data);
            });
        }
    }
    private int dp(int n) { return Ui.dp(this,n); }
    private LinearLayout column() { LinearLayout l=new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    private TextView text(String value,int size,int color) { return Ui.text(this,value,size,color); }
    /** "UK| MOVIES" → "UK", "Sport" → "SP": a short badge for bouquet rows. */
    /**
     * "PL| OGÓLNOTEMATYCZNE" → {"PL","Ogólnotematyczne"}: the provider's country tag goes into the round badge and the
     * shouting all-caps name becomes readable. Names without a tag stay as they are.
     */
    private static final Set<String> ACRONYMS=new HashSet<>(Arrays.asList("TV","HD","FHD","UHD","SD","4K","VIP","PL","UK","US","EN","DE","HBO","TVN","TVP","BBC","CNN","ESPN","VOD","PPV","MMA","UFC","NBA","NFL","NHL","F1","AXN","AMC","MTV","ID","USA"));
    private static final java.util.regex.Pattern TAGGED=java.util.regex.Pattern.compile("^\\s*\\|?\\s*([A-Za-z0-9+]{2,5})\\s*\\|\\s*(.+)$"),SHOW_TIME=java.util.regex.Pattern.compile("^\\s*\\d{1,2}:\\d{2}\\s*[–-]\\s*\\d{1,2}:\\d{2}\\s+"),
        IS_4K=java.util.regex.Pattern.compile("\\b(4K|UHD)\\b"),IS_FHD=java.util.regex.Pattern.compile("\\bFHD\\b"),IS_HD=java.util.regex.Pattern.compile("\\bHD\\b");
    static String[] bouquetLabel(String label) {
        java.util.regex.Matcher tagged=TAGGED.matcher(label);
        String tag="",name=label.trim();
        if(tagged.matches()) { tag=tagged.group(1).toUpperCase(Locale.ROOT); name=tagged.group(2).trim(); }
        if(name.length()>3 && name.equals(name.toUpperCase(Locale.ROOT)) && !name.equals(name.toLowerCase(Locale.ROOT))) {
            StringBuilder out=new StringBuilder(name.length()); boolean start=true;
            for(String word:name.toLowerCase(new Locale("pl","PL")).split(" ",-1)) {
                if(!start) out.append(' '); start=false;
                // Acronyms, numbers and bracketed tags (TV, HD, VIP, 4K, (NA)) keep their capitals; ordinary words are capitalised.
                boolean keep=ACRONYMS.contains(word.toUpperCase(Locale.ROOT)) || word.matches(".*[0-9+].*") || word.startsWith("(");
                out.append(keep?word.toUpperCase(Locale.ROOT):word.isEmpty()?word:Character.toUpperCase(word.charAt(0))+word.substring(1));
            }
            name=out.toString();
        }
        return new String[]{tag,name};
    }
    private static String initials(String label) {
        String clean=label.replaceAll("[^\\p{L}\\p{N} ]"," ").trim(); if(clean.isEmpty()) return "•";
        String[] words=clean.split("\\s+"); String first=words[0];
        if(first.length()<=3 && first.equals(first.toUpperCase(Locale.ROOT))) return first;
        return words.length>1?(first.substring(0,1)+words[1].substring(0,1)).toUpperCase(Locale.ROOT):first.substring(0,Math.min(2,first.length())).toUpperCase(Locale.ROOT);
    }
    private String title(String kind) { return kind.equals("tv")?"Telewizja na żywo":kind.equals("movie")?"Filmy":"Seriale"; }
    @Override protected void attachBaseContext(android.content.Context base) { super.attachBaseContext(base); android.content.res.Configuration scale=DisplaySettings.override(base); if(scale!=null) applyOverrideConfiguration(scale); }
    @Override public void onCreate(Bundle state) {
        DisplaySettings.apply(this); super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON|WindowManager.LayoutParams.FLAG_SECURE);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        TvBrowseState location=readLocation(state==null?navigationStore().getString("location",""):state.getString("location",""));
        if(location!=null) applyLocation(location);
        // Faster start: decrypt and decode the saved section in parallel with the account check, so it is ready when needed.
        if(!home) { final String warm=section; Thread warming=new Thread(() -> new LibraryStore(getApplicationContext()).warm(warm),"tv-library-warm"); warming.setPriority(Thread.NORM_PRIORITY); warming.start(); }
        build(); loadAccount();
    }
    private void loadAccount() {
        worker.execute(() -> { try { account=new TvAccountStore(this).load(); } catch(Exception ignored) {} runOnUiThread(() -> { if(!isDestroyed()) { accountRead=true; if(!home) load(section); else fillHome(); } }); });
    }
    private void build() {
        page=column(); page.setBackgroundColor(0); page.setClipChildren(false); page.setClipToPadding(false); DisplaySettings.pad(page,dp(TvSideRail.WIDTH+27),dp(17),dp(34),dp(7)); // the menu takes the left edge; Fire TV "Calibrate display" covers cropped screens
        header=new LinearLayout(this); header.setGravity(Gravity.CENTER_VERTICAL); page.addView(header,new LinearLayout.LayoutParams(-1,dp(34)));
        body=column(); body.setClipChildren(false); LinearLayout.LayoutParams bodySize=new LinearLayout.LayoutParams(-1,0,1); bodySize.topMargin=dp(12); page.addView(body,bodySize);
        status=text("",13,Ui.MUTED); status.setSingleLine(true); status.setEllipsize(android.text.TextUtils.TruncateAt.END); status.setGravity(Gravity.CENTER_VERTICAL); page.addView(status,new LinearLayout.LayoutParams(-1,dp(24)));
        // One backdrop for every screen: navy, warmed by a soft glow of the selected title's artwork.
        root=new FrameLayout(this); root.setBackgroundColor(Ui.BG); root.setClipChildren(false);
        backdrop=new BackdropView(this); root.addView(backdrop,new FrameLayout.LayoutParams(-1,-1));
        root.addView(page,new FrameLayout.LayoutParams(-1,-1)); facts=new TvFacts(this);
        notice=text("",14,Ui.TEXT); notice.setSingleLine(true); notice.setEllipsize(android.text.TextUtils.TruncateAt.END); notice.setPadding(dp(14),dp(8),dp(14),dp(8)); notice.setBackground(Ui.shape(this,Ui.shade(0xF0),10,0x33FFFFFF)); notice.setVisibility(View.GONE);
        FrameLayout.LayoutParams noticeAt=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.END); noticeAt.rightMargin=dp(34); noticeAt.leftMargin=dp(TvSideRail.WIDTH+27); noticeAt.bottomMargin=dp(12); root.addView(notice,noticeAt);
        status.addTextChangedListener(new android.text.TextWatcher() { public void beforeTextChanged(CharSequence text,int a,int b,int c) {} public void onTextChanged(CharSequence text,int a,int b,int c) {} public void afterTextChanged(android.text.Editable text) { announce(); } });
        setContentView(root); Ui.localize(root);
        if(home) showHome(); else showCatalog();
    }
    private android.content.SharedPreferences navigationStore() { return getSharedPreferences("tv-navigation",MODE_PRIVATE); }
    private TvBrowseState readLocation(String value) { try { return value==null || value.isEmpty()?null:json.fromJson(value,TvBrowseState.class); } catch(RuntimeException malformed) { return null; } }
    private void applyLocation(TvBrowseState location) {
        pendingLocation=location; home=location.home(); section=location.section(); group=location.group(); query=location.query(); onlyFavorites=location.favorites();
        seriesFolderUrl=location.folderId(); seriesTitle=location.folderTitle(); catalogGrid=location.grid(); parentLocation=location.parent();
    }
    private TvBrowseState location() {
        Channel selected=selected(); int selectedIndex=selected==null?0:Math.max(0,shown.indexOf(selected));
        int first=0,top=0,categoryFirst=0,categoryTop=0; boolean focused=false; String shelfKey=""; int shelfIndex=0;
        if(shelves!=null) { first=shelves.firstVisible(); top=shelves.offset(); categoryFirst=shelves.horizontalFirst(); categoryTop=shelves.horizontalOffset(); focused=shelves.hasFocus(); shelfKey=shelves.shelf(); shelfIndex=shelves.index(); }
        else if(showcase!=null) { shelfKey=showcase.moved()?showcase.tab():""; shelfIndex=showcase.index(); focused=showcase.hasFocus(); }
        else if(list!=null && posters!=null) {
            AbsListView content=contentView(); first=content.getFirstVisiblePosition(); View chosen=content.getSelectedView(); top=chosen==null?0:chosen.getTop(); focused=content.hasFocus();
            if(bouquets!=null) { categoryFirst=bouquets.getSelectedItemPosition(); View selectedCategory=bouquets.getSelectedView(); categoryTop=selectedCategory==null?0:selectedCategory.getTop(); }
        }
        return new TvBrowseState(home,section,group,query,onlyFavorites,seriesTitle.isEmpty()?"":seriesFolderUrl,seriesTitle,TvBrowseState.id(selected),selected==null?"":selected.name(),selectedIndex,first,top,categoryFirst,categoryTop,focused,catalogGrid,shelfKey,shelfIndex,parentLocation);
    }
    private void rememberLocation() {
        if(pendingLocation!=null && !catalogReady) return;
        TvBrowseState location=location(); android.content.SharedPreferences.Editor edit=navigationStore().edit().putString("location",json.toJson(location));
        if(!home) edit.putString("last-browse",json.toJson(location)).putString("section-"+section,json.toJson(location)); edit.apply();
    }
    private void restoreLocation(TvBrowseState location) {
        if(location==null || location.home()) { pendingLocation=location; showHome(); return; }
        generation++; busy=false; applyLocation(location); catalogReady=false; items=new ArrayList<>(); shown=new ArrayList<>(); groups=new ArrayList<>(); seriesFolders=Collections.emptyMap(); showCatalog(); focusNavigation(); load(section);
    }
    private void restoreContent(TvBrowseState location) {
        if(location==null || home) return;
        if(shelves!=null) return; // Shelf submit restores both axes and the focused card.
        ui.post(() -> {
            if(home || list==null || pendingLocation!=location) return;
            AbsListView content=contentView(); int selected=location.locate(shown);
            if(location.contentFocus()) content.requestFocus(); else if(bouquets!=null) bouquets.requestFocus();
            content.setSelection(selected);
            if(content instanceof ListView) ((ListView)content).setSelectionFromTop(selected,location.top());
            else if(content instanceof GridView) ((GridView)content).setSelection(selected);
            if(bouquets!=null && bouquets.getVisibility()==View.VISIBLE) bouquets.setSelectionFromTop(group.isEmpty()?0:Math.max(0,groups.indexOf(group)+1),location.categoryTop());
            rebinding=false; pendingLocation=null;
        });
    }
    private boolean shelfLayout() { return !section.equals("tv") && seriesTitle.isEmpty() && !catalogGrid && navigationStore().getString("view-"+section,"shelves").equals("shelves"); }
    private int activeTab() { return home?0:section.equals("tv")?1:section.equals("movie")?2:3; }
    /** The start page has no status line; what happens in the background appears there for a few seconds. */
    private TextView notice; private boolean quiet;
    private final Runnable hideNotice=() -> notice.setVisibility(View.GONE);
    private void announce() { ui.removeCallbacks(hideNotice); boolean show=home && !quiet && status.getText().length()>0; notice.setVisibility(show?View.VISIBLE:View.GONE); if(show) { notice.setText(status.getText()); ui.postDelayed(hideNotice,7000); } }
    private void calm() { quiet=true; status.setText(""); quiet=false; }
    private void addNavigation() {
        header.removeAllViews();
        if(home) { TextView brand=text("",27,Ui.TEXT); brand.setTypeface(Typeface.create("sans-serif-black",Typeface.NORMAL)); brand.setLetterSpacing(-.05f); brand.setIncludeFontPadding(false); android.text.SpannableString logo=new android.text.SpannableString(Ui.BRAND); logo.setSpan(new android.text.style.ForegroundColorSpan(Ui.TV_GOLD),2,4,0); brand.setText(logo); header.addView(brand,new LinearLayout.LayoutParams(0,-2,1)); }
        else { heading=text(title(section),22,Ui.TEXT); heading.setTypeface(null,Typeface.BOLD); heading.setSingleLine(true); heading.setEllipsize(android.text.TextUtils.TruncateAt.END); header.addView(heading,new LinearLayout.LayoutParams(0,-2,1)); }
        TextClock date=TopBar.clock(this,"EEE, d MMM",14,Ui.MUTED); date.setPadding(dp(16),0,dp(16),0); header.addView(date); header.addView(TopBar.clock(this,"HH:mm",22,Ui.TEXT));
        status.setVisibility(home?View.GONE:View.VISIBLE);
        int inset=page.getPaddingLeft()-dp(TvSideRail.WIDTH+27); if(menu!=null) root.removeView(menu);
        menu=new TvSideRail(this,activeTab(),inset,page.getPaddingTop()-dp(17),index -> { if(index==0) showHome(); else if(index<=3) open(new String[]{"tv","movie","series"}[index-1]); else if(index==4) { if(home) open("movie"); search(); } else if(home) homeOptions(); else catalogOptions(); });
        navigationTabs=menu.buttons; root.addView(menu,new FrameLayout.LayoutParams(inset+dp(TvSideRail.WIDTH),-1));
    }
    /** Right from the menu returns to what was selected on the page. */
    private void focusContent() { if(home) { if(showcase!=null) showcase.focusCurrent(); } else if(shelves!=null) shelves.focusCurrent(); else if(bouquets!=null) { if(bouquets.getVisibility()==View.VISIBLE) bouquets.requestFocus(); else contentView().requestFocus(); } }
    private static String focusName(View view) { return view==null?"null":view.getClass().getSimpleName()+(view.getContentDescription()!=null?"/"+view.getContentDescription():view instanceof TextView?"/"+((TextView)view).getText():""); }
    private void focusNavigation() { if(BuildConfig.DEBUG) { StackTraceElement[] from=new Throwable().getStackTrace(); TvShelfView.trace("focusNavigation from "+(from.length>1?from[1].getMethodName()+":"+from[1].getLineNumber():"?")+(from.length>2?" < "+from[2].getMethodName()+":"+from[2].getLineNumber():"")); } if(navigationTabs!=null) navigationTabs[activeTab()].requestFocus(); }
    private TvShelfView createShelves() {
        return new TvShelfView(this,new TvShelfView.Actions() {
            public void selected(Channel channel,String row,int index) { describeCard(channel,row); }
            public void open(Channel channel) { openCard(channel); }
            public void more(TvShelfCatalog.Shelf row) { openShelfGrid(row); }
            public void options(Channel channel) { TvActivity.this.options(channel); }
            public void navigation() { }
        });
    }
    private void clearCatalogViews() { if(livePreview!=null) { livePreview.destroy(); livePreview=null; } shelves=null; showcase=null; hero=null; emptyState=null; list=null; posters=null; bouquets=null; rail=null; rows=null; covers=null; selectionInfo=null; }
    private void openCard(Channel channel) {
        if(!home) { select(channel); return; }
        LibraryStore.Watched seen=watched.get(channel.url()); rememberLocation();
        if(channel.kind().equals("tv")) play(channel);
        else if(channel.kind().equals("episode")) { startActivity(playerIntent(channel).putExtra("episodes_series",seen==null?"":seen.seriesUrl()).putExtra("series_title",seen==null?"":seen.series()).putExtra("series_art",seen==null?"":seen.art())); }
        // A series put together from a playlist opens as a folder of the series section; Back returns here.
        else if(channel.url().startsWith("local-series:")) { TvBrowseState here=location(); restoreLocation(new TvBrowseState(false,"series","","",false,channel.url(),channel.name(),"","",0,0,0,0,0,true,false,"",0,here)); }
        else select(channel);
    }
    private void showHome() {
        busy=false; generation++;
        if(!home && list!=null || !home && shelves!=null) rememberLocation();
        homeRecovery=pendingLocation!=null && pendingLocation.home() && !pendingLocation.shelfKey().isEmpty()?pendingLocation:null;
        home=true; seriesTitle=""; parentLocation=null; catalogGrid=false; pendingLocation=null; ui.removeCallbacks(guideRows); body.removeAllViews(); clearCatalogViews(); addNavigation();
        heading=text("",22,Ui.TEXT); // detached: shared code may name the page, the start page shows the brand instead
        showcase=new TvShowcase(this,facts,new TvShowcase.Actions() {
            public void open(Channel channel) { openCard(channel); }
            public void all(String tab) { String kind=tab.equals("live")?"tv":tab; TvActivity.this.open(kind); }
            public void options(Channel channel) { if(channel.kind().equals("episode")) openCard(channel); else TvActivity.this.options(channel); }
            public void picture(String url) { glow(url,0); }
            public void source() { sourceDialog(); }
        });
        body.addView(showcase,new LinearLayout.LayoutParams(-1,-1)); calm(); showBackdrop(); fillHome(); showcase.focusCurrent();
        rememberLocation(); loadHome(); ui.postDelayed(this::prefetchLibrary,1200);
    }
    /** Shows what is already known; called again whenever another part of the start page is ready. */
    private void fillHome() {
        if(!home || showcase==null) return;
        List<TvShowcase.Tab> tabs=new ArrayList<>();
        if(newMovies!=null && !newMovies.items().isEmpty()) tabs.add(new TvShowcase.Tab("movie",newMovies.dated()?"Nowe filmy":"Filmy",newMovies.items(),"Wszystkie filmy"));
        if(newSeries!=null && !newSeries.items().isEmpty()) tabs.add(new TvShowcase.Tab("series",newSeries.dated()?"Nowe seriale":"Seriale",newSeries.items(),"Wszystkie seriale"));
        if(!unfinished.isEmpty()) tabs.add(new TvShowcase.Tab("recent","Oglądaj dalej",unfinished,""));
        if(!stations.isEmpty()) tabs.add(new TvShowcase.Tab("live","Na żywo",stations,"Wszystkie kanały"));
        boolean welcome=accountRead && homeReady && account==null && tabs.isEmpty();
        showcase.submit(tabs,stations,watched,welcome?"Dodaj swoje źródło":homeReady?"Biblioteka jest pusta":"Wczytywanie biblioteki…",welcome?"Naciśnij OK i zeskanuj kod telefonem. Adres listy lub dane konta wpiszesz wygodnie na telefonie.":homeReady?"Otwórz TV, Filmy lub Seriale w menu po lewej albo odśwież źródło w Opcjach.":"",welcome);
        if(homeRecovery!=null) for(TvShowcase.Tab tab:tabs) if(tab.key().equals(homeRecovery.shelfKey())) { showcase.restore(tab.key(),homeRecovery.shelfIndex()); homeRecovery=null; break; }
    }
    private boolean accountRead;
    /** The glow follows the selected title; before anything is selected it takes the first one in the library. */
    private void showBackdrop() {
        if(backdrop==null) return; String art="";
        if(home) { if(newMovies!=null && !newMovies.items().isEmpty()) art=newMovies.items().get(0).logo(); }
        else if(!section.equals("tv") && !shown.isEmpty()) art=shown.get(0).logo();
        glow(art,0);
    }
    private final Runnable glowing=new Runnable() { public void run() { if(backdrop!=null) backdrop.show(glowArt); } };
    private String glowArt="";
    /** Waits until the selection rests, so moving quickly along a row does not repaint the whole screen. */
    private void glow(String art,int delay) { glowArt=art; ui.removeCallbacks(glowing); if(delay==0) glowing.run(); else ui.postDelayed(glowing,delay); }
    private void describeCard(Channel channel,String row) {
        if(channel!=null) describe(channel);
        if(channel!=null) glow(channel.logo(),260);
        if(hero==null) return;
        if(channel==null) hero.show("Pokaż wszystkie",row);
        else { String part=onlyFavorites && channel.kind().equals("series")?savedSeries(channel).describe(favorites):""; hero.show(NewestTitles.bare(channel.name())[1],(channel.kind().equals("series")?"Serial":"Film")+(channel.group().isEmpty()?"":" · "+bouquetLabel(channel.group())[1])+(part.isEmpty()?"":" · ★ "+part)); }
    }
    private static final int NEWEST=18,STATIONS=12;
    /** Every part is shown as soon as it is known; nothing here asks the provider. */
    private void loadHome() {
        final int request=++homeRequest;
        homeWorker.execute(() -> {
            if(request!=homeRequest) return; LibraryStore store=new LibraryStore(this); List<LibraryStore.Watched> seen=store.watched(); Map<String,LibraryStore.Watched> index=new HashMap<>(); for(LibraryStore.Watched item:seen) index.put(item.channel().url(),item);
            List<Channel> live=new ArrayList<>(),started=new ArrayList<>(); Set<String> stars=new HashSet<>();
            try { live=pickStations(store,seen,stars); } catch(Exception empty) { /* No library yet. */ }
            started=pickUnfinished(seen); final List<Channel> channels=live,rest=started;
            homePart(request,() -> { stations=channels; unfinished=rest; watched=index; },false);
            NewestTitles.Result films=null,shows=null; try { films=store.newest("movie",NEWEST); } catch(Exception empty) { /* The tab is left out. */ } final NewestTitles.Result movies=films; homePart(request,() -> { if(movies!=null) newMovies=movies; },false);
            try { shows=store.newest("series",NEWEST); shows=new NewestTitles.Result(TvCatalog.series(shows.items()).items(),shows.dated()); } catch(Exception empty) { /* The tab is left out. */ } final NewestTitles.Result series=shows; homePart(request,() -> { if(series!=null) newSeries=series; },true);
        });
    }
    private void homePart(int request,Runnable part,boolean last) { runOnUiThread(() -> { if(isDestroyed() || request!=homeRequest) return; part.run(); if(last) homeReady=true; if(home) { fillHome(); if(showcase!=null && !showcase.moved()) showBackdrop(); } }); }
    /** Channels watched last, then the favourites, then the first ones of the list. */
    private List<Channel> pickStations(LibraryStore store,List<LibraryStore.Watched> seen,Set<String> stars) throws Exception {
        List<Channel> result=new ArrayList<>(),known=catalogs.get("tv"); Set<String> names=new HashSet<>(); stars.addAll(store.loadFavorites()); if(known==null) known=store.previewSection("tv",400);
        List<Channel> order=new ArrayList<>(); for(LibraryStore.Watched item:seen) if(item.channel().kind().equals("tv")) order.add(item.channel()); for(Channel channel:known) if(stars.contains(channel.url())) order.add(channel); order.addAll(known.subList(0,Math.min(400,known.size())));
        for(Channel channel:order) { if(result.size()==STATIONS) break; if(channel.kind().equals("tv") && !channel.url().isEmpty() && !channel.separator() && !NewestTitles.adult(channel) && names.add(TvShowcase.station(channel).toLowerCase(Locale.ROOT))) result.add(channel); } return result;
    }
    /** Films and episodes that were started and not finished, newest first; films watched before this list existed are found by their progress. */
    private List<Channel> pickUnfinished(List<LibraryStore.Watched> seen) {
        List<Channel> result=new ArrayList<>(); Set<String> urls=new HashSet<>();
        for(LibraryStore.Watched item:seen) { Channel channel=item.channel(); if(channel.kind().equals("tv")) continue; WatchProgress.Entry entry=WatchProgress.read(this,channel.url()); if(!entry.completed() && entry.position()>=60000 && !(entry.duration()>0 && entry.position()>entry.duration()-120000) && urls.add(channel.url())) result.add(channel); }
        List<Channel> films=catalogs.get("movie"); if(films!=null) { Map<String,Long> older=WatchProgress.inProgress(this,films); if(!older.isEmpty()) { Map<String,Channel> found=new HashMap<>(); for(Channel film:films) if(older.containsKey(film.url())) found.put(film.url(),film); for(String url:older.keySet()) if(urls.add(url)) result.add(found.get(url)); } }
        return result.size()>12?new ArrayList<>(result.subList(0,12)):result;
    }
    private void homeOptions() {
        new Ui.Dialog(this).setTitle("Opcje").setItems(new String[]{"Konto","Źródło","Odśwież źródło","Ustawienia","O aplikacji","Wyjście"},(d,i) -> {
            switch(i) { case 0: account(); break; case 1: sourceDialog(); break; case 2: refresh(); break; case 3: settings(); break; case 4: info(); break; case 5: finish(); break; }
        }).show();
    }
    private void open(String kind) { if(!home && section.equals(kind)) return; busy=false; if(!home) rememberLocation(); TvBrowseState saved=readLocation(navigationStore().getString("section-"+kind,""));
        // A section tab always opens its catalogue: never inside one series' episode list, which hid every other series.
        while(saved!=null && !saved.folderTitle().isEmpty()) saved=saved.parent();
        // A series opened from home has home as its parent: then open the section's catalogue fresh instead of going home.
        if(saved!=null && (saved.home() || !kind.equals(saved.section()))) saved=null;
        if(saved!=null) { restoreLocation(saved); return; } generation++; section=kind; group=""; query=""; seriesTitle=""; seriesFolderUrl=""; parentLocation=null; pendingLocation=null; catalogGrid=false; catalogReady=false; onlyFavorites=false; seriesFolders=Collections.emptyMap(); items=new ArrayList<>(); shown=new ArrayList<>(); groups=new ArrayList<>(); home=false; showCatalog(); focusNavigation(); load(kind); }
    /** Built off the UI thread: separator rows are dropped here so opening a section does no per-item regex work on screen. */
    private TvCatalog.Catalog presentation(String kind,List<Channel> channels) { TvCatalog.Catalog catalog=kind.equals("series")?TvCatalog.series(channels):new TvCatalog.Catalog(channels,Collections.emptyMap()); return new TvCatalog.Catalog(Channel.withoutSeparators(catalog.items()),catalog.folders()); }
    private void applyCatalog(TvCatalog.Catalog catalog) {
        catalogReady=true;
        items=catalog.items(); seriesFolders=catalog.folders();
        if(!seriesTitle.isEmpty()) {
            List<Channel> episodes=seriesFolders.get(seriesFolderUrl);
            if(episodes!=null) { seriesRootItems=items; items=TvCatalog.seasons(episodes); }
            else { seriesTitle=""; seriesFolderUrl=""; parentLocation=null; group=""; showCatalog(); }
        }
        TvBrowseState restore=pendingLocation; rebuildGroups(); restoreContent(restore);
        if(restore==null && shelves==null) { if(bouquets.getVisibility()==View.VISIBLE) bouquets.requestFocus(); else contentView().requestFocus(); }
    }
    private Object sectionLock(String kind) { return sectionLocks.computeIfAbsent(kind,key -> new Object()); }
    /** Prepares every saved section once per source in the background (decrypt + presentation), never downloading from the provider. */
    private void prefetchLibrary() {
        if(prefetched || account==null || isDestroyed()) return; prefetched=true; final int epoch=sourceEpoch; final TvAccountStore.Account target=account;
        prefetcher.execute(() -> {
            for(String kind:new String[]{"tv","movie","series"}) {
                if(isDestroyed() || epoch!=sourceEpoch) return;
                // Never compete with playback for the CPU: stop while a player is in front and resume on the next home visit.
                if(!foreground) { prefetched=false; return; }
                try {
                    synchronized(sectionLock(kind)) {
                        if(preparedCatalogs.containsKey(kind)) continue;
                        // Only the library already saved on the device is prepared; provider downloads still happen when a section is opened.
                        if(target.type().equals("xtream") && !getPreferences(MODE_PRIVATE).getBoolean("loaded-"+kind,false)) continue;
                        List<Channel> loaded=catalogs.get(kind); if(loaded==null) loaded=new LibraryStore(this).loadSection(kind,new HashSet<>());
                        if(loaded.isEmpty() || kind.equals("series") && target.type().equals("m3u") && M3uSeries.groups(loaded)<3) continue; // completed from the panel when opened
                        if(epoch!=sourceEpoch) return;
                        catalogs.put(kind,loaded); TvCatalog.Catalog prepared=presentation(kind,loaded); preparedCatalogs.put(kind,prepared); runOnUiThread(() -> { if(home && !isDestroyed()) loadHome(); });
                    }
                } catch(Exception ignored) { /* The section is loaded normally when opened. */ }
            }
        });
    }
    private void load(String kind) {
        TvCatalog.Catalog prepared=preparedCatalogs.get(kind); if(prepared!=null) { busy=false; applyCatalog(prepared); return; }
        if(busy) return; final int request=++generation; busy=true; status.setText("Wczytywanie biblioteki…");
        final int epoch=sourceEpoch;
        worker.execute(() -> { synchronized(sectionLock(kind)) {
            // Waits only while the background prefetch is preparing this very section, then reuses its result.
            TvCatalog.Catalog ready=preparedCatalogs.get(kind);
            if(ready!=null) { runOnUiThread(() -> { if(isDestroyed() || request!=generation || epoch!=sourceEpoch) return; busy=false; applyCatalog(ready); }); return; }
            try {
                List<Channel> loaded=catalogs.get(kind);
                if(loaded==null) { Set<String> stars=new HashSet<>(); loaded=new LibraryStore(this).loadSection(kind,stars); runOnUiThread(() -> favorites.addAll(stars)); }
                // M3U playlists from Xtream panels often omit series; fetch them from the panel once and keep them in the library.
                // Checked once per source and app start when the saved series look incomplete (fewer than 3 categories).
                if(kind.equals("series") && M3uSeries.groups(loaded)<3 && account!=null && account.type().equals("m3u") && !panelSeriesChecked) {
                    panelSeriesChecked=true;
                    List<Channel> fuller=M3uSeries.preferFuller(loaded,M3uSeries.panelSeries(source,account.server(),this::progress));
                    if(fuller!=loaded && epoch==sourceEpoch) { new LibraryStore(this).updateSection("series",fuller); loaded=fuller; }
                    else if(!M3uSeries.panelError.isEmpty()) progress("Seriale z panelu niedostępne: "+M3uSeries.panelError);
                }
                if(account!=null && account.type().equals("xtream") && !getPreferences(MODE_PRIVATE).getBoolean("loaded-"+kind,false)) {
                    final List<Channel> cached=loaded; final TvCatalog.Catalog cachedView=presentation(kind,cached);
                    if(!cached.isEmpty()) runOnUiThread(() -> {
                        if(isDestroyed() || request!=generation || epoch!=sourceEpoch) return;
                        applyCatalog(cachedView); status.setText("Zapisana biblioteka · sprawdzanie aktualizacji…");
                    });
                    try {
                        loaded=source.xtreamSection(account.server(),account.user(),account.password(),kind,this::progress);
                        if(isDestroyed() || epoch!=sourceEpoch) return;
                        LibraryStore store=new LibraryStore(this); store.updateSection(kind,loaded);
                        getPreferences(MODE_PRIVATE).edit().putBoolean("loaded-"+kind,true).apply();
                    } catch(Exception failure) {
                        if(cached.isEmpty()) throw failure;
                        if(epoch==sourceEpoch) catalogs.put(kind,cached);
                        runOnUiThread(() -> {
                            if(isDestroyed() || request!=generation || epoch!=sourceEpoch) return;
                            busy=false; applyCatalog(cachedView); status.setText("Dostawca niedostępny · korzystasz z zapisanej biblioteki.");
                        });
                        return;
                    }
                }
                if(epoch==sourceEpoch) catalogs.put(kind,loaded); final TvCatalog.Catalog result=presentation(kind,loaded); if(epoch==sourceEpoch) preparedCatalogs.put(kind,result);
                runOnUiThread(() -> { if(isDestroyed() || request!=generation || epoch!=sourceEpoch) return; busy=false; applyCatalog(result); });
            } catch(Exception e) { runOnUiThread(() -> { if(!isDestroyed() && request==generation && epoch==sourceEpoch) { busy=false; status.setText("Nie udało się wczytać biblioteki."); error("Nie można pobrać katalogu. Sprawdź połączenie i ważność źródła."); } }); }
        } });
    }
    private void progress(String value) { runOnUiThread(() -> { if(!isDestroyed()) status.setText(value); }); }
    private void showCatalog() {
        home=false; scrolling=false; body.removeAllViews(); showBackdrop();
        if(shelfLayout()) { showStreamingCatalog(); return; }
        clearCatalogViews(); addNavigation();
        LinearLayout split=new LinearLayout(this);
        bouquets=new ListView(this); bouquets.setId(View.generateViewId()); bouquets.setDivider(null); bouquets.setSelector(Look.cursorOver(this,14)); bouquets.setDrawSelectorOnTop(true); bouquets.setDividerHeight(dp(2)); bouquets.setItemsCanFocus(false); bouquets.setPadding(dp(6),dp(6),dp(6),dp(6)); bouquets.setClipToPadding(false); bouquets.setBackground(Look.panel(this,18)); bouquets.setVerticalScrollBarEnabled(false);
        bouquets.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(AdapterView<?> parent) {}
            public void onItemSelected(AdapterView<?> parent,View view,int position,long id) { if(parent==bouquets && parent.hasFocus() && !busy && !rebinding) browseGroup(position); }
        });
        bouquets.setOnItemClickListener((parent,view,position,id) -> chooseGroup(position,true));
        bouquets.setOnKeyListener((view,key,event) -> {
            if(key!=KeyEvent.KEYCODE_DPAD_RIGHT) return false;
            if(event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0) chooseGroup(bouquets.getSelectedItemPosition(),true);
            return true;
        });
        // Category grids keep the category list on the left too, so another category is one press away.
        int sidebar=section.equals("tv") || !seriesTitle.isEmpty() || catalogGrid?(getResources().getDisplayMetrics().widthPixels/getResources().getDisplayMetrics().density>=1100?240:214):0;
        if(sidebar==0) bouquets.setVisibility(View.GONE);
        LinearLayout.LayoutParams railSize=new LinearLayout.LayoutParams(dp(sidebar),-1); railSize.rightMargin=dp(sidebar==0?0:12); split.addView(bouquets,railSize);
        FrameLayout catalog=new FrameLayout(this);
        list=new ListView(this); list.setId(View.generateViewId()); list.setDivider(new ColorDrawable(0)); list.setDividerHeight(dp(6)); list.setVerticalScrollBarEnabled(false); list.setItemsCanFocus(false); list.setDrawSelectorOnTop(true); list.setSelector(Look.cursor(this,14,0x1FFFFFFF));
        rows=new BaseAdapter() {
            public int getCount() { return shown.size(); } public Object getItem(int p) { return shown.get(p); } public long getItemId(int p) { return p; }
            public View getView(int p,View reused,ViewGroup parent) { return channelRow(shown.get(p),reused,p); }
        };
        list.setOnScrollListener(new AbsListView.OnScrollListener() {
            public void onScrollStateChanged(AbsListView view,int state) { scrolling=state!=SCROLL_STATE_IDLE; scheduleGuides(); }
            public void onScroll(AbsListView view,int first,int count,int total) { scheduleGuides(); }
        }); list.setAdapter(rows); catalog.addView(list,new FrameLayout.LayoutParams(-1,-1));
        posters=new GridView(this); posters.setId(View.generateViewId()); posters.setNumColumns(getResources().getDisplayMetrics().widthPixels/getResources().getDisplayMetrics().density>=1100?7:6); posters.setHorizontalSpacing(dp(8)); posters.setVerticalSpacing(dp(8)); posters.setVerticalScrollBarEnabled(false);
        covers=new BaseAdapter() {
            public int getCount() { return shown.size(); } public Object getItem(int p) { return shown.get(p); } public long getItemId(int p) { return p; }
            public View getView(int p,View reused,ViewGroup parent) { return poster(shown.get(p),reused); }
        }; posters.setDrawSelectorOnTop(true); posters.setSelector(Look.cursor(this,16,0x1AFFFFFF)); posters.setAdapter(covers); catalog.addView(posters,new FrameLayout.LayoutParams(-1,-1));
        AdapterView.OnItemSelectedListener selected=new AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(AdapterView<?> parent) {}
            public void onItemSelected(AdapterView<?> parent,View view,int position,long id) { if(parent==contentView() && position>=0 && position<shown.size()) describe(shown.get(position)); }
        }; list.setOnItemSelectedListener(selected); posters.setOnItemSelectedListener(selected);
        AdapterView.OnItemClickListener click=(parent,view,position,id) -> select(shown.get(position)); list.setOnItemClickListener(click); posters.setOnItemClickListener(click);
        AdapterView.OnItemLongClickListener menu=(parent,view,position,id) -> { options(shown.get(position)); return true; }; list.setOnItemLongClickListener(menu); posters.setOnItemLongClickListener(menu);
        bouquets.setNextFocusRightId(contentView().getId()); list.setNextFocusLeftId(bouquets.getId()); posters.setNextFocusLeftId(bouquets.getId());
        int tab=section.equals("tv")?1:section.equals("movie")?2:3;
        // Left leads to the menu; there is nothing above or below the lists to lose the focus to.
        bouquets.setNextFocusLeftId(navigationTabs[tab].getId()); if(sidebar==0) { list.setNextFocusLeftId(navigationTabs[tab].getId()); posters.setNextFocusLeftId(navigationTabs[tab].getId()); }
        for(View column:new View[]{bouquets,list,posters}) { column.setNextFocusUpId(column.getId()); column.setNextFocusDownId(column.getId()); }
        split.addView(catalog,new LinearLayout.LayoutParams(0,-1,1));
        if(section.equals("tv")) {
            livePreview=new LivePreview(this,true,null,this::play,() -> { if(rows!=null) rows.notifyDataSetChanged(); },true);
            LinearLayout.LayoutParams previewSize=new LinearLayout.LayoutParams(dp(livePreview.televisionWidth()),-1); previewSize.leftMargin=dp(14); split.addView(livePreview.panel,previewSize);
            list.setNextFocusRightId(livePreview.controls().getId());
            livePreview.controls().setNextFocusLeftId(list.getId());
        }
        body.addView(split,new LinearLayout.LayoutParams(-1,0,1));
        selectionInfo=text("",15,Ui.TEXT); selectionInfo.setSingleLine(true); selectionInfo.setGravity(Gravity.CENTER_VERTICAL); selectionInfo.setEllipsize(android.text.TextUtils.TruncateAt.END); selectionInfo.setPadding(dp(sidebar==0?6:sidebar+18),0,0,0); selectionInfo.setContentDescription("Wybrana pozycja"); body.addView(selectionInfo,new LinearLayout.LayoutParams(-1,dp(30)));
        if(section.equals("tv")) selectionInfo.setVisibility(View.GONE); // the live preview card already names the selected channel
        filter(); if(bouquets.getVisibility()==View.VISIBLE) bouquets.requestFocus(); else contentView().requestFocus();
    }
    private void showStreamingCatalog() {
        clearCatalogViews(); addNavigation();
        // Canal+ style: categories always visible on the left, Netflix style shelves on the right.
        LinearLayout split=new LinearLayout(this);
        rail=new ListView(this); rail.setId(View.generateViewId()); rail.setDivider(null); rail.setSelector(Look.cursorOver(this,14)); rail.setDrawSelectorOnTop(true); rail.setDividerHeight(dp(2)); rail.setItemsCanFocus(false); rail.setVerticalScrollBarEnabled(false);
        rail.setOnItemClickListener((parent,view,position,id) -> openRail(position));
        // Canal+ style: the category list is always shown on the left. It is focusable only after Left on the first card,
        // so initial focus and returning from a category grid always land on the remembered card.
        rail.setFocusable(false); rail.setBackground(Look.panel(this,18)); rail.setPadding(dp(6),dp(6),dp(6),dp(6)); rail.setClipToPadding(false);
        rail.setOnFocusChangeListener((view,focused) -> { if(!focused) view.setFocusable(false); });
        rail.setOnKeyListener((view,key,event) -> {
            if(key!=KeyEvent.KEYCODE_DPAD_RIGHT) return false;
            if(event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0 && shelves!=null) shelves.focusCurrent();
            return true;
        });
        LinearLayout side=column(); side.addView(rail,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout.LayoutParams sideSize=new LinearLayout.LayoutParams(dp(getResources().getDisplayMetrics().widthPixels/getResources().getDisplayMetrics().density>=1100?230:196),-1); sideSize.rightMargin=dp(14); split.addView(side,sideSize);
        boolean compact=getResources().getDisplayMetrics().heightPixels/getResources().getDisplayMetrics().density<650; LinearLayout stage=column(); hero=new HeroBanner(this,compact); stage.addView(hero,new LinearLayout.LayoutParams(-1,dp(compact?96:132)));
        FrameLayout content=new FrameLayout(this); shelves=createShelves(); content.addView(shelves,new FrameLayout.LayoutParams(-1,-1));
        emptyState=text("Brak pozycji. Wybierz kategorię lub odśwież źródło.",19,Ui.MUTED); emptyState.setGravity(Gravity.CENTER); content.addView(emptyState,new FrameLayout.LayoutParams(-1,-1));
        stage.addView(content,new LinearLayout.LayoutParams(-1,0,1)); split.addView(stage,new LinearLayout.LayoutParams(0,-1,1)); body.addView(split,new LinearLayout.LayoutParams(-1,0,1)); bindRail(); filter();
rail.setNextFocusUpId(rail.getId()); rail.setNextFocusDownId(rail.getId());
    }
    /** Left category list for films and series: all, my list, then the provider's categories. */
    private void bindRail() {
        if(rail==null) return;
        List<String> labels=new ArrayList<>(); labels.add("Wszystkie"); labels.add("★ Moja lista"); for(String name:groups) labels.add(bouquetLabel(name)[1]);
        rail.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_list_item_1,labels) {
            @Override public View getView(int p,View reused,ViewGroup parent) {
                TextView row=(TextView)super.getView(p,reused,parent); boolean active=p==0?!onlyFavorites:p==1 && onlyFavorites;
                row.setLayoutParams(new AbsListView.LayoutParams(-1,-2)); row.setTextSize(15); if(p>1) row.setContentDescription(groups.get(p-2)); else row.setContentDescription(null); row.setTextColor(active?Ui.TV_GOLD:Ui.SOFT); row.setTypeface(null,active?Typeface.BOLD:Typeface.NORMAL);
                row.setMinHeight(dp(44)); row.setMaxLines(2); row.setEllipsize(android.text.TextUtils.TruncateAt.END); row.setPadding(dp(16),dp(6),dp(10),dp(6)); row.setBackground(active?Ui.shape(TvActivity.this,0x24FFFFFF,14,0):null); return row;
            }
        });
    }
    private void openRail(int position) {
        if(position==0) { if(onlyFavorites) { onlyFavorites=false; filter(); bindRail(); } if(shelves!=null) shelves.focusCurrent(); return; }
        if(position==1) { onlyFavorites=!onlyFavorites; filter(); bindRail(); if(shelves!=null) shelves.focusCurrent(); return; }
        String chosen=groups.get(position-2); openShelfGrid(new TvShelfCatalog.Shelf(chosen,chosen,Collections.emptyList(),0));
    }
    private boolean listMode() { return section.equals("tv") || !seriesTitle.isEmpty() || navigationStore().getString("view-"+section,"shelves").equals("list"); }
    private AbsListView contentView() { return listMode()?list:posters; }
    /** Every bouquet restarts the live preview, so bouquets passed quickly on the way are skipped. */
    private int browsedGroup;
    private final Runnable browsing=() -> { if(!home && bouquets!=null && bouquets.hasFocus() && !busy && !rebinding && bouquets.getSelectedItemPosition()==browsedGroup) chooseGroup(browsedGroup,false); };
    private long browsedAt;
    private void browseGroup(int position) {
        browsedGroup=position; ui.removeCallbacks(browsing); if(position<0 || position>groups.size() || (position==0?"":groups.get(position-1)).equals(group)) return;
        // One press answers at once; only a quick run through the list waits until it rests.
        long now=android.os.SystemClock.uptimeMillis(),pause=section.equals("tv")?350:150; boolean running=now-browsedAt<pause; browsedAt=now;
        if(running) ui.postDelayed(browsing,pause); else chooseGroup(position,false);
    }
    private void chooseGroup(int position,boolean enter) {
        ui.removeCallbacks(browsing);
        if(position<0 || position>groups.size()) return;
        String next=position==0?"":groups.get(position-1);
        if(!next.equals(group)) { group=next; query=""; filter(); contentView().setSelection(0); bouquets.invalidateViews(); }
        if(enter) { contentView().requestFocus(); if(!shown.isEmpty()) contentView().setSelection(0); }
    }
    private void catalogOptions() {
        List<String> actions=new ArrayList<>(); actions.add("Kategorie"); actions.add("☆ Ulubione"); actions.add("Sortuj"); if(!section.equals("tv") && seriesTitle.isEmpty()) actions.add("Widok"); actions.add("Źródło"); actions.add("Konto"); actions.add("Ustawienia"); actions.add("Odśwież źródło"); actions.add("Główna");
        new Ui.Dialog(this).setTitle("Opcje katalogu").setItems(actions.toArray(new String[0]),(d,index) -> {
            switch(actions.get(index)) { case "Kategorie": categories(); break; case "☆ Ulubione": onlyFavorites=!onlyFavorites; filter(); break; case "Sortuj": sort(); break; case "Źródło": sourceDialog(); break; case "Konto": account(); break; case "Ustawienia": settings(); break; case "Odśwież źródło": refresh(); break; case "Główna": showHome(); break; case "Widok": chooseView(); break; }
        }).setNegativeButton("Zamknij",null).show();
    }
    private void chooseView() {
        String[] values={"shelves","grid","list"}; String current=navigationStore().getString("view-"+section,"shelves");
        new Ui.Dialog(this).setTitle("Widok biblioteki").setSingleChoiceItems(new String[]{"Rzędy okładek","Siatka plakatów","Lista"},Math.max(0,Arrays.asList(values).indexOf(current)),(d,index) -> {
            TvBrowseState before=location(); navigationStore().edit().putString("view-"+section,values[index]).apply(); catalogGrid=false; parentLocation=null;
            pendingLocation=new TvBrowseState(false,section,group,query,onlyFavorites,"","",before.selectedId(),before.selectedName(),before.selectedIndex(),0,0,0,0,true,false,before.shelfKey(),before.shelfIndex(),null);
            d.dismiss(); showCatalog(); rebuildGroups(); restoreContent(pendingLocation);
        }).setNegativeButton("Zamknij",null).show();
    }
    private void categories() {
        List<String> labels=new ArrayList<>(); labels.add(seriesTitle.isEmpty()?"Cała oferta":"Wszystkie odcinki"); labels.addAll(groups);
        List<String> visible=new ArrayList<>(labels); ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_list_item_single_choice,visible);
        EditText search=new EditText(this); search.setSingleLine(true); search.setHint("Szukaj bukietu, np. UK Movies"); search.setTextSize(16);
        search.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence text,int start,int count,int after) {} public void onTextChanged(CharSequence text,int start,int before,int count) { String value=text.toString(); adapter.clear(); for(String label:labels) if(value.isEmpty() || TitleSearch.matches(label,value)) adapter.add(label); adapter.notifyDataSetChanged(); } public void afterTextChanged(android.text.Editable text) {}
        });
        new Ui.Dialog(this).setTitle(section.equals("tv")?"Bukiety TV":"Kategorie · "+title(section)).setView(Ui.inset(search)).setSingleChoiceItems(adapter,-1,(d,index) -> {
            String selected=adapter.getItem(index); TvBrowseState before=location(); group=selected.equals(labels.get(0))?"":selected; query=""; d.dismiss();
            if(shelves!=null && !home && !group.isEmpty()) { openShelfGrid(new TvShelfCatalog.Shelf(group,group,Collections.emptyList(),0)); parentLocation=before; }
            else { filter(); if(shelves!=null) shelves.focusCurrent(); else if(!shown.isEmpty()) { contentView().requestFocus(); contentView().setSelection(0); } }
        }).setPositiveButton("Odśwież źródło",(d,w) -> refresh()).setNegativeButton("Zamknij",null).show();
    }
    private void openShelfGrid(TvShelfCatalog.Shelf row) {
        parentLocation=location(); group=row.key(); query=""; catalogGrid=true; pendingLocation=null; showCatalog(); rebuildGroups(); contentView().requestFocus(); contentView().setSelection(0);
    }
    private void describe(Channel channel) {
        if(!home && shelves==null && !channel.kind().equals("tv")) glow(channel.logo(),260);
        if(selectionInfo==null) return;
        List<Channel> folder=seriesFolders.get(channel.url());
        selectionInfo.setText(channel.name()+(folder==null?"":" · "+Ui.counted(folder.size(),"odcinek","odcinki","odcinków")));
    }
    private View channelRow(Channel channel,View reused,int position) {
        ChannelRow row=reused!=null && reused.getTag() instanceof ChannelRow?(ChannelRow)reused.getTag():null;
        if(row==null) {
            // Channel card: dark logo box, bold name with quality/EPG badges, current programme with a slim progress bar, favourite star.
            row=new ChannelRow(); row.view=new LinearLayout(this); row.view.setGravity(Gravity.CENTER_VERTICAL); row.view.setPadding(dp(10),dp(7),dp(14),dp(7)); row.view.setMinimumHeight(dp(60));
            row.number=text("",13,Ui.MUTED); row.number.setGravity(Gravity.CENTER); row.view.addView(row.number,new LinearLayout.LayoutParams(dp(30),-2));
            FrameLayout logoBox=new FrameLayout(this); logoBox.setBackground(Ui.shape(this,Look.WELL,10,0)); logoBox.setPadding(dp(5),dp(4),dp(5),dp(4));
            row.initials=text("",10,Ui.SOFT); row.initials.setGravity(Gravity.CENTER); row.initials.setMaxLines(2); row.initials.setEllipsize(android.text.TextUtils.TruncateAt.END); row.initials.setTypeface(null,Typeface.BOLD); logoBox.addView(row.initials,new FrameLayout.LayoutParams(-1,-1)); row.logo=new ImageView(this); row.logo.setScaleType(ImageView.ScaleType.FIT_CENTER); logoBox.addView(row.logo,new FrameLayout.LayoutParams(-1,-1)); row.view.addView(logoBox,new LinearLayout.LayoutParams(dp(62),dp(46)));
            LinearLayout copy=column(); copy.setPadding(dp(12),0,dp(8),0);
            LinearLayout head=new LinearLayout(this); head.setGravity(Gravity.CENTER_VERTICAL);
            row.name=text("",17,Ui.TEXT); row.name.setTypeface(null,Typeface.BOLD); row.name.setSingleLine(true); row.name.setEllipsize(android.text.TextUtils.TruncateAt.END); head.addView(row.name,new LinearLayout.LayoutParams(0,-2,1)); // the mark keeps its place at the end of the line
            row.badges=text("",10,0xFFD5DEE1); row.badges.setSingleLine(true); row.badges.setTypeface(null,Typeface.BOLD); row.badges.setLetterSpacing(.06f); row.badges.setPadding(dp(7),dp(2),dp(7),dp(2)); row.badges.setBackground(Ui.shape(this,0x24FFFFFF,8,0));
            copy.addView(head,new LinearLayout.LayoutParams(-1,-2));
            LinearLayout line=new LinearLayout(this); line.setGravity(Gravity.CENTER_VERTICAL); line.setPadding(0,dp(3),0,0);
            row.epg=text("",14,Ui.MUTED); row.epg.setSingleLine(true); row.epg.setEllipsize(android.text.TextUtils.TruncateAt.END); line.addView(row.epg,new LinearLayout.LayoutParams(0,-2,1));
            row.progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal); row.progress.setMax(1000); row.progress.setProgressTintList(ColorStateList.valueOf(Ui.TV_GOLD)); row.progress.setProgressBackgroundTintList(ColorStateList.valueOf(Ui.TV_LINE));
            LinearLayout.LayoutParams chip=new LinearLayout.LayoutParams(-2,-2); chip.leftMargin=dp(8); head.addView(row.badges,chip);
            copy.addView(line,new LinearLayout.LayoutParams(-1,-2)); LinearLayout.LayoutParams bar=new LinearLayout.LayoutParams(-1,dp(3)); bar.topMargin=dp(5); copy.addView(row.progress,bar); row.view.addView(copy,new LinearLayout.LayoutParams(0,-2,1));
            row.star=text("",20,Ui.TV_GOLD); row.view.addView(row.star); row.view.setTag(row);
        }
        row.channel=channel; row.requested=false; row.name.setText(channel.kind().equals("tv")?TvShowcase.station(channel):channel.name()); row.view.setContentDescription(channel.name()); row.star.setText(isFavorite(channel)?"★":"");
        row.number.setText(channel.kind().equals("tv") && position>=0?String.valueOf(position+1):""); row.number.setVisibility(channel.kind().equals("tv")?View.VISIBLE:View.GONE);
        boolean playing=livePreview!=null && channel.url().equals(livePreview.selectedUrl());
        // Transparent rows let the teal list cursor show through; the channel in the preview gets a faint tint and amber name.
        if(row.tinted==null || row.tinted!=playing) { row.tinted=playing; row.view.setBackground(rowBackground(playing)); } row.name.setTextColor(playing?Ui.TV_GOLD:Ui.TEXT);
        String badge=badges(channel); row.badges.setText(badge); row.badges.setVisibility(badge.isEmpty()?View.GONE:View.VISIBLE);
        if(channel.kind().equals("tv")) showGuide(row,GuideRepository.get(this).peek(channel,false)); else { row.epg.setText(channel.group()); row.epg.setVisibility(View.VISIBLE); }
        boolean noLogo=channel.logo().isEmpty(); row.initials.setText(noLogo?channel.kind().equals("tv")?TvShowcase.station(channel):initials(channel.name()):""); row.initials.setVisibility(noLogo?View.VISIBLE:View.GONE); // no empty grey box for channels without a logo
        ImageLoader.get(this).load(channel.logo(),row.logo,dp(52),dp(38)); scheduleGuides(); return row.view;
    }
    private void showGuide(ChannelRow row,GuideRepository.Data data) {
        String current=data==null || data.programs().isEmpty()?"":GuideRepository.summary(data,System.currentTimeMillis()/1000).split("\\n",2)[0];
        if(current.startsWith("Brak aktualnego")) current="";
        current=SHOW_TIME.matcher(current).replaceFirst("");
        row.epg.setText(current);
        // A channel without a programme or badges keeps its height; only the name moves to the middle of the card.
        ((View)row.name.getParent()).setTranslationY(current.isEmpty() && row.badges.getVisibility()!=View.VISIBLE?dp(14):0);
        long now=System.currentTimeMillis()/1000; Guide.Program playing=null;
        if(data!=null) for(Guide.Program program:data.programs()) if(program.current(now)) playing=program;
        if(row.progress!=null) { row.progress.setVisibility(playing==null?View.INVISIBLE:View.VISIBLE); if(playing!=null) row.progress.setProgress((int)Math.max(0,Math.min(1000,(now-playing.start())*1000/Math.max(1,playing.end()-playing.start())))); }
    }
    private android.graphics.drawable.Drawable rowBackground(boolean playing) { return playing?Look.glass(this,14):Look.panel(this,14); }
    /** Country and quality beside the channel name; the arrow means that programmes can be played from the archive. */
    private String badges(Channel channel) {
        String name=channel.name().toUpperCase(Locale.ROOT); List<String> parts=new ArrayList<>(); String country=NewestTitles.bare(channel.name())[0]; if(!country.isEmpty() && group.isEmpty()) parts.add(country);
        if(IS_4K.matcher(name).find()) parts.add("4K"); else if(IS_FHD.matcher(name).find()) parts.add("FHD"); else if(IS_HD.matcher(name).find()) parts.add("HD");
        if(channel.archiveDays()>0) parts.add("↶");
        return String.join("  ",parts);
    }
    private View poster(Channel channel,View reused) {
        Poster card=reused!=null && reused.getTag() instanceof Poster?(Poster)reused.getTag():null;
        int columns=Math.max(1,posters.getNumColumns());
        int available=posters.getWidth()>0?posters.getWidth():getResources().getDisplayMetrics().widthPixels-dp(48+220);
        int width=Math.max(dp(60),(available-dp(8)*(columns-1))/columns-dp(12)),height=width*3/2; // same 2:3 posters as on the shelves
        if(card==null) {
            card=new Poster(); card.view=column(); card.view.setPadding(dp(6),dp(6),dp(6),dp(4));
            card.artwork=new FrameLayout(this); card.artwork.setBackground(Ui.shape(this,Ui.SURFACE_HIGH,12,0)); card.artwork.setClipToOutline(true); card.view.addView(card.artwork,new LinearLayout.LayoutParams(-1,height));
            card.placeholder=text("",15,Ui.MUTED); card.placeholder.setGravity(Gravity.CENTER); card.placeholder.setPadding(dp(8),dp(8),dp(8),dp(8)); card.placeholder.setMaxLines(4); card.artwork.addView(card.placeholder,new FrameLayout.LayoutParams(-1,-1));
            card.image=new PosterImage(this) { @Override public void setImageDrawable(android.graphics.drawable.Drawable drawable) { super.setImageDrawable(drawable); setBackgroundColor(drawable==null?0:Ui.SURFACE_HIGH); } }; /* covers the title placeholder */
            card.artwork.addView(card.image,new FrameLayout.LayoutParams(-1,-1));
            card.badge=text("★",16,Ui.STAR); card.badge.setGravity(Gravity.CENTER); card.badge.setBackground(Ui.shape(this,0xCC0A0D14,14,0));
            FrameLayout.LayoutParams badgeSize=new FrameLayout.LayoutParams(dp(30),dp(30),Gravity.TOP|Gravity.END); badgeSize.topMargin=dp(6); badgeSize.rightMargin=dp(6); card.artwork.addView(card.badge,badgeSize);
            card.name=text("",14,0xFFC3CDD1); card.name.setGravity(Gravity.CENTER_HORIZONTAL); card.name.setSingleLine(true); card.name.setEllipsize(android.text.TextUtils.TruncateAt.END); card.name.setPadding(dp(4),dp(6),dp(4),0); card.view.addView(card.name,new LinearLayout.LayoutParams(-1,-2)); card.view.setTag(card);
        }
        if(card.artwork.getLayoutParams().height!=height) card.artwork.setLayoutParams(new LinearLayout.LayoutParams(-1,height));
        ImageLoader.get(this).load(channel.logo(),card.image,width,height); card.placeholder.setText(NewestTitles.bare(channel.name())[1]); card.badge.setVisibility(isFavorite(channel)?View.VISIBLE:View.GONE); card.name.setText(NewestTitles.bare(channel.name())[1]); card.view.setContentDescription(channel.name()); return card.view;
    }
    private void rebuildGroups() {
        String sortMode=getPreferences(MODE_PRIVATE).getString("sort-"+section,"provider");
        if(countsSource!=items || !sortMode.equals(countsMode)) { countsCache=BouquetOrder.counts(items,sortMode); countsSource=items; countsMode=sortMode; } // reused while browsing bouquets
        Map<String,Integer> counts=countsCache; groups=new ArrayList<>(counts.keySet());
        List<String> labels=new ArrayList<>(); labels.add(seriesTitle.isEmpty()?"Cała oferta":"Wszystkie odcinki"); labels.addAll(groups);
        if(shelves!=null) { bindRail(); filter(); return; }
        rebinding=true;
        final int total=items.size();
        // Bouquet rail as in the reference: round badge with the bouquet's initials, name, and the channel count under the active one.
        bouquets.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_list_item_1,labels) {
            @Override public View getView(int p,View reused,ViewGroup parent) {
                LinearLayout row=reused instanceof LinearLayout?(LinearLayout)reused:null; TextView badge,name,count;
                if(row==null) {
                    row=new LinearLayout(TvActivity.this); row.setGravity(Gravity.CENTER_VERTICAL); row.setLayoutParams(new AbsListView.LayoutParams(-1,-2)); row.setMinimumHeight(dp(50)); row.setPadding(dp(10),dp(6),dp(10),dp(6));
                    badge=text("",11,Ui.TEXT); badge.setGravity(Gravity.CENTER); badge.setTypeface(null,Typeface.BOLD); row.addView(badge,new LinearLayout.LayoutParams(dp(32),dp(32)));
                    LinearLayout copy=column(); copy.setPadding(dp(12),0,0,0); name=text("",15,Ui.TEXT); name.setMaxLines(2); name.setEllipsize(android.text.TextUtils.TruncateAt.END); copy.addView(name);
                    count=text("",12,Ui.MUTED); copy.addView(count); row.addView(copy,new LinearLayout.LayoutParams(0,-2,1));
                } else { badge=(TextView)row.getChildAt(0); LinearLayout copy=(LinearLayout)row.getChildAt(1); name=(TextView)copy.getChildAt(0); count=(TextView)copy.getChildAt(1); }
                String label=getItem(p); boolean active=p==0?group.isEmpty():group.equals(groups.get(p-1));
                String[] parts=bouquetLabel(label); badge.setText(p==0?section.equals("tv")?"TV":"•":parts[0].isEmpty()?initials(label):parts[0]); badge.setTextColor(active?Ui.ON_ACCENT:Ui.TEXT); row.setBackground(active?Ui.shape(TvActivity.this,0x24FFFFFF,14,0):null); badge.setBackground(Ui.shape(TvActivity.this,active?Ui.TV_GOLD:0x1FFFFFFF,16,0));
                name.setText(parts[1]); name.setContentDescription(label); name.setTextColor(active?Ui.TV_GOLD:Ui.SOFT); name.setTypeface(null,active?Typeface.BOLD:Typeface.NORMAL);
                Integer size=p==0?Integer.valueOf(total):counts.get(groups.get(p-1)); count.setText(size==null?"":(section.equals("tv")?Ui.counted(size,"kanał","kanały","kanałów"):Ui.counted(size,"pozycja","pozycje","pozycji"))); count.setVisibility(active && size!=null?View.VISIBLE:View.GONE);
                return row;
            }
        }); bouquets.setSelection(group.isEmpty()?0:Math.max(0,groups.indexOf(group)+1)); filter(); if(pendingLocation==null) ui.post(() -> rebinding=false);
    }
    /** Seasons of the open playlist series that are on the list as a whole. */
    private Set<Integer> openSeriesSaved;
    private void filter() {
        partlySaved=SavedSeries.partly(favorites); openSeriesSaved=null;
        if(!seriesTitle.isEmpty()) { SavedSeries open=openSeries(); openSeriesSaved=new HashSet<>(); for(Channel channel:items) { int season=TvCatalog.season(channel); if(open.season(favorites,season)) openSeriesSaved.add(season); } }
        if(home) return;
        TvBrowseState anchor=pendingLocation!=null?pendingLocation:location(); boolean firstFocus=shelves!=null && shelves.selected()==null;
        shown=new ArrayList<>(); String[] tokens=TitleSearch.tokens(query); Map<String,Boolean> matchingGroups=new HashMap<>();
        for(Channel channel:items) if((group.isEmpty() || group.equals(channel.group())) && (!onlyFavorites || isFavorite(channel)) && (tokens.length==0 || matchingGroups.computeIfAbsent(channel.group(),value -> TitleSearch.score(TitleSearch.normalize(value),tokens)>=0) || TitleSearch.score(TitleSearch.normalize(channel.name()),tokens)>=0)) shown.add(channel);
        if(shelves!=null) {
            List<TvShelfCatalog.Shelf> data=TvShelfCatalog.build(shown,getPreferences(MODE_PRIVATE).getString("sort-"+section,"provider"));
            boolean focus=catalogReady && (firstFocus || anchor.contentFocus()); shelves.submit(data,anchor,focus); if(!focus && pendingLocation!=null) focusNavigation(); if(catalogReady) pendingLocation=null;
            if(emptyState!=null) emptyState.setVisibility(catalogReady && shown.isEmpty()?View.VISIBLE:View.GONE);
            Channel first=shelves.selected()!=null?shelves.selected():data.isEmpty() || data.get(0).channels().isEmpty()?null:data.get(0).channels().get(0);
            if(first!=null) describeCard(first,""); else if(hero!=null) hero.show(title(section),"");
            heading.setText(title(section)+(onlyFavorites?" · Moja lista":"")+(group.isEmpty()?"":" · "+bouquetLabel(group)[1]));
            status.setText(busy?"Wczytywanie biblioteki…":Ui.counted(shown.size(),"pozycja","pozycje","pozycji")+"  ·  ← kategorie  ·  ↑↓ rzędy  ·  OK szczegóły  ·  Menu opcje"); return;
        }
        if(list==null) return;
        if(rows!=null) rows.notifyDataSetChanged(); if(covers!=null) covers.notifyDataSetChanged();
        boolean television=listMode(); list.setVisibility(television?View.VISIBLE:View.GONE); posters.setVisibility(television?View.GONE:View.VISIBLE);
        if(livePreview!=null) { livePreview.show(shown,true,group+"|"+query+"|"+onlyFavorites); if(foreground) livePreview.resume(); }
        heading.setText(!seriesTitle.isEmpty()?seriesTitle:title(section)+(onlyFavorites?" · Ulubione":"")+(group.isEmpty()?"":" · "+bouquetLabel(group)[1]));
        if(bouquets.getVisibility()==View.VISIBLE) bouquets.setNextFocusRightId(contentView().getId());
        if(selectionInfo!=null) { if(shown.isEmpty()) selectionInfo.setText(""); else describe(shown.get(Math.max(0,Math.min(shown.size()-1,contentView().getSelectedItemPosition())))); }
        status.setText(busy?"Wczytywanie biblioteki…":shown.isEmpty()?"Brak pozycji. Zmień kategorię lub dodaj źródło.":(livePreview!=null?Ui.counted(shown.size(),"kanał","kanały","kanałów")+" · OK podgląd / pełny ekran · Menu opcje":Ui.counted(shown.size(),"pozycja","pozycje","pozycji")+" · ↑↓ wybór · OK otwórz · Menu opcje · Wstecz menu"));
    }
    private Channel selected() { if(home || shown.isEmpty()) return null; if(shelves!=null) return shelves.selected(); if(list==null || posters==null) return null; int index=contentView().getSelectedItemPosition(); return index>=0 && index<shown.size()?shown.get(index):null; }
    private void options(Channel channel) {
        List<String> actions=new ArrayList<>(); if(channel.kind().equals("movie")) actions.add("Szczegóły filmu"); actions.add(channel.kind().equals("series")?"Odcinki":"Odtwórz"); if(channel.kind().equals("tv")) actions.add("Program TV i archiwum"); boolean episode=!seriesTitle.isEmpty() && channel.kind().equals("episode");
        actions.add(isFavorite(channel)?"Usuń z ulubionych":"Dodaj do ulubionych"); final int season=TvCatalog.season(channel);
        if(episode) { actions.add(openSeries().season(favorites,season)?"Usuń sezon z Mojej listy":"Dodaj cały sezon do Mojej listy"); actions.add(openSeries().whole(favorites)?"Usuń cały serial z Mojej listy":"Dodaj cały serial do Mojej listy"); }
        else if(channel.kind().equals("series") && isFavorite(channel) && !favorites.contains(channel.url())) actions.add("Dodaj cały serial do Mojej listy");
        new Ui.Dialog(this).setTitle(channel.name()).setItems(actions.toArray(new String[0]),(d,index) -> { String action=actions.get(index); if(action.contains("ulubionych")) favorite(channel); else if(action.contains("sezon")) { openSeries().toggleSeason(favorites,season); favoritesChanged(); } else if(action.contains("cały serial")) { (episode?openSeries():savedSeries(channel)).toggleSeries(favorites); favoritesChanged(); } else if(action.startsWith("Program")) GuideDialog.open(this,channel,worker,this::play); else if(action.equals("Odtwórz")) play(channel); else select(channel); }).setNegativeButton("Zamknij",null).show();
    }
    private void favorite(Channel channel) {
        if(!seriesTitle.isEmpty()) openSeries().toggleEpisode(favorites,new SavedSeries.Part(TvCatalog.season(channel),channel.url()));
        else if(isFavorite(channel)) { if(channel.kind().equals("series")) savedSeries(channel).remove(favorites); else favorites.remove(channel.url()); } else favorites.add(channel.url());
        favoritesChanged();
    }
    private SavedSeries savedSeries(Channel series) { return SavedSeries.of(series.url(),seriesFolders.get(series.url())); }
    /** The playlist series whose episodes are on the screen. */
    private SavedSeries openSeries() { return SavedSeries.of(seriesFolderUrl,seriesFolders.get(seriesFolderUrl)); }
    private Set<String> partlySaved=Collections.emptySet();
    private void favoritesChanged() {
        final Set<String> saved=new HashSet<>(favorites); LibraryStore.favoritesChanged(saved);
        worker.execute(() -> { try { new LibraryStore(this).saveFavorites(saved); } catch(Exception ignored) {} }); filter();
    }
    private boolean isFavorite(Channel channel) {
        if(favorites.contains(channel.url()) || partlySaved.contains(channel.url())) return true;
        if(!seriesTitle.isEmpty() && channel.kind().equals("episode") && openSeriesSaved!=null) return openSeriesSaved.contains(TvCatalog.season(channel));
        List<Channel> episodes=seriesFolders.get(channel.url()); if(episodes!=null) for(Channel episode:episodes) if(favorites.contains(episode.url())) return true;
        return false;
    }
    private void select(Channel channel) {
        rememberLocation();
        if(channel.kind().equals("tv") && livePreview!=null && !channel.url().equals(livePreview.selectedUrl())) { livePreview.select(channel); return; }
        if(seriesFolders.containsKey(channel.url())) { openLocalSeries(channel); return; }
        if(channel.kind().equals("series")) startActivity(SeriesActivity.intent(this,channel,true)); else if(channel.kind().equals("movie")) startActivity(new Intent(this,MovieActivity.class).putExtra("television",true).putExtra("url",channel.url()).putExtra("name",channel.name()).putExtra("group",channel.group()).putExtra("logo",channel.logo())); else play(channel);
    }
    private void openLocalSeries(Channel folder) {
        TvBrowseState before=location(); seriesRootItems=items; seriesFolderUrl=folder.url(); parentLocation=before;
        generation++; busy=false; items=TvCatalog.seasons(seriesFolders.get(folder.url())); seriesTitle=folder.name(); group=""; query=""; onlyFavorites=false; pendingLocation=null; showCatalog(); rebuildGroups(); contentView().requestFocus(); contentView().setSelection(0);
    }
    private void closeLocalSeries() { TvBrowseState parent=parentLocation; if(parent!=null) restoreLocation(parent); else { seriesTitle=""; seriesFolderUrl=""; parentLocation=null; items=seriesRootItems==null?new ArrayList<>():seriesRootItems; group=""; showCatalog(); rebuildGroups(); } }
    private Intent playerIntent(Channel channel) { return new Intent(this,PlayerActivity.class).putExtra("television",true).putExtra("url",channel.url()).putExtra("name",channel.name()).putExtra("kind",channel.kind()).putExtra("group",channel.group()).putExtra("logo",channel.logo()).putExtra("guide",channel.guideUrl()).putExtra("epgId",channel.epgId()).putExtra("days",channel.archiveDays()).putExtra("timezone",channel.timezone()); }
    private void play(Channel channel) {
        rememberLocation(); Intent intent=playerIntent(channel);
        if(channel.kind().equals("episode") && !seriesTitle.isEmpty() && seriesFolders.containsKey(seriesFolderUrl)) intent.putExtra("episodes_session",EpisodeQueue.remember(seriesFolders.get(seriesFolderUrl))).putExtra("episodes_series",seriesFolderUrl).putExtra("series_title",seriesTitle).putExtra("series_art",channel.logo());
        if(channel.kind().equals("tv")) {
            if(home) { startActivity(intent.putExtra("navigation_scope",false)); return; }
            intent.putExtra("navigation_session",LiveChannelQueue.remember(shown,channel.url())).putExtra("navigation_scope",true).putExtra("navigation_group",group).putExtra("navigation_query",query).putExtra("navigation_favorites",onlyFavorites);
            if(livePreview!=null && channel.url().equals(livePreview.selectedUrl())) { fullscreenToken=livePreview.handoff(); intent.putExtra("playback_handoff",fullscreenToken).putExtra("return_preview",true); startActivityForResult(intent,LIVE_FULLSCREEN); return; }
        }
        startActivity(intent);
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data); if(request!=LIVE_FULLSCREEN) return;
        PlaybackHandoff.discard(fullscreenToken); fullscreenToken=null;
        if(result!=RESULT_OK || data==null || data.getStringExtra("url")==null) return;
        String token=data.getStringExtra("playback_handoff"),returned=data.getStringExtra("url");
        if(isDestroyed() || isFinishing() || livePreview==null || !section.equals("tv")) { PlaybackHandoff.discard(token); return; }
        Channel channel=null; int index=-1; for(int i=0;i<shown.size();i++) if(shown.get(i).url().equals(returned)) { channel=shown.get(i); index=i; break; }
        if(channel==null) for(Channel item:items) if(item.url().equals(returned)) { // chosen from another bouquet in the player's panel
            boolean stars=data.getBooleanExtra("navigation_favorites",false) && isFavorite(item); String chosen=data.getStringExtra("navigation_group"); group=stars?"":chosen!=null && (chosen.isEmpty() || chosen.equals(item.group()))?chosen:item.group(); onlyFavorites=stars; query=""; pausedLocation=null; pendingLocation=null; rebuildGroups();
            for(int i=0;i<shown.size();i++) if(shown.get(i).url().equals(returned)) { channel=shown.get(i); index=i; break; } break;
        }
        if(channel==null) { PlaybackHandoff.discard(token); return; }
        int top=pausedLocation==null?0:pausedLocation.top();
        pausedLocation=null; pendingLocation=null; livePreview.receive(token,channel); list.requestFocus(); list.setSelectionFromTop(index,top); rememberLocation();
    }
    private void search() { EditText field=new EditText(this); field.setSingleLine(true); field.setText(query); field.setHint("Tytuł lub kanał"); field.setSelection(field.getText().length()); new Ui.Dialog(this).setTitle("Szukaj w sekcji").setView(Ui.inset(field)).setPositiveButton("Szukaj",(d,w) -> { query=field.getText().toString().trim(); group=""; filter(); }).setNegativeButton("Anuluj",null).show(); }
    private void sort() { new Ui.Dialog(this).setTitle("Kolejność kategorii").setItems(BouquetOrder.LABELS,(d,index) -> { getPreferences(MODE_PRIVATE).edit().putString("sort-"+section,BouquetOrder.MODES[index]).apply(); rebuildGroups(); }).show(); }
    private void account() {
        if(loadingAccount) return; loadingAccount=true;
        worker.execute(() -> {
            try {
                List<Channel> channels=new LibraryStore(this).loadSection("tv",new HashSet<>()); Set<String> bouquets=new HashSet<>(); for(Channel channel:channels) bouquets.add(channel.group());
                runOnUiThread(() -> {
                    loadingAccount=false; if(isFinishing() || isDestroyed()) return;
                    okhttp3.HttpUrl address=account==null?null:okhttp3.HttpUrl.parse(account.server()==null?"":account.server()); String host=account==null?"Nie dodano źródła":address==null?"Nieprawidłowy zapis źródła":address.host();
                    new Ui.Dialog(this).setTitle("Konto i biblioteka").setMessage("Źródło: "+host+"\nKanały TV: "+Ui.count(channels.size())+"\nBukiety TV: "+Ui.count(bouquets.size())+"\n\nDane dostępu są przechowywane w zaszyfrowanej bibliotece.").setPositiveButton("Zmień źródło",(d,w) -> sourceDialog()).setNegativeButton("Zamknij",null).show();
                });
            } catch(Exception failure) { runOnUiThread(() -> { loadingAccount=false; error("Nie można odczytać konta i biblioteki."); }); }
        });
    }
    private void settings() {
        new Ui.Dialog(this).setTitle("Ustawienia").setItems(new String[]{"Źródło: dodaj lub zmień","Źródło: odśwież listę","Połączenie internetowe (bufor)","Program TV (EPG): własny link XMLTV","Ekran i wygląd","O aplikacji"},(d,index) -> {
            if(index==0) sourceDialog(); else if(index==1) refresh(); else if(index==2) PlaybackSettings.choose(this,() -> {}); else if(index==3) EpgSettings.choose(this,() -> GuideRepository.get(this).invalidateFailures()); else if(index==4) DisplaySettings.choose(this); else info();
        }).setNegativeButton("Zamknij",null).show();
    }
    private void info() { new Ui.Dialog(this).setTitle(Ui.APP_NAME+" "+BuildConfig.VERSION_NAME).setMessage("Telewizja na żywo, filmy i seriale z Twojego źródła IPTV.\nProgram TV (EPG) i archiwum zależą od dostawcy.\n\nOK: wybierz lub odtwórz\nStrzałki: nawigacja\nMenu / przytrzymanie OK: opcje pozycji\nPlay/Pause: sterowanie odtwarzaniem").setPositiveButton("OK",null).show(); }
    private void error(String message) { if(!isFinishing() && !isDestroyed()) new Ui.Dialog(this).setTitle(Ui.APP_NAME).setMessage(message).setPositiveButton("OK",null).show(); }
    private void sourceDialog() {
        if(busy || refreshing) return;
        new Ui.Dialog(this).setTitle("Dodaj źródło").setItems(new String[]{"Dodaj przez telefon · ta sama sieć Wi-Fi","Konto Xtream Codes · wpisz pilotem","Adres listy M3U · wpisz pilotem"},(d,index) -> {
            if(index==0) { if(phoneSetup==null) phoneSetup=new TvPhoneSetup(this); phoneSetup.show(this::importSource); }
            else sourceForm(index==1);
        }).setNegativeButton("Anuluj",null).show();
    }
    private void sourceForm(boolean xtream) {
        LinearLayout fields=column(); fields.setPadding(dp(24),dp(12),dp(24),0);
        EditText address=new EditText(this); address.setHint(xtream?"Serwer http:// lub https://":"Adres listy M3U"); address.setSingleLine(true); address.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI); fields.addView(address);
        EditText user=new EditText(this),password=new EditText(this); user.setHint("Login"); user.setSingleLine(true); password.setHint("Hasło"); password.setSingleLine(true); password.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD); password.setTypeface(Typeface.DEFAULT);
        if(xtream) { fields.addView(user); fields.addView(password); }
        AlertDialog dialog=new Ui.Dialog(this).setTitle(xtream?"Konto Xtream Codes":"Lista M3U").setView(fields).setPositiveButton("Połącz",null).setNegativeButton("Anuluj",null).create(); dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try { SourceClient.validate(address.getText().toString()); } catch(IllegalArgumentException e) { address.setError("Podaj poprawny adres http:// lub https://"); return; }
            if(xtream && (user.getText().toString().trim().isEmpty() || password.getText().toString().isEmpty())) { user.setError("Wpisz login i hasło"); return; }
            TvAccountStore.Account next=new TvAccountStore.Account(xtream?"xtream":"m3u",address.getText().toString().trim(),user.getText().toString().trim(),password.getText().toString()); dialog.dismiss(); importSource(next);
        });
    }
    private void refresh() { if(busy) return; if(account==null) sourceDialog(); else importSource(account); }
    private void importSource(TvAccountStore.Account next) { importSource(next,false); }
    /** quiet: an automatic retry, which never shows a dialog. */
    private void importSource(TvAccountStore.Account next,boolean quiet) {
        if(busy || refreshing) return;
        final boolean sameSource=next.equals(account), saved=sameSource && catalogReady; refreshing=true; busy=!sameSource || !catalogReady; final int epoch=++sourceEpoch; generation++;
        status.setText(sameSource && catalogReady?"Aktualizacja źródła w tle…":"Łączenie ze źródłem…");
        final Set<String> savedFavorites=new HashSet<>(favorites);
        sourceWorker.execute(() -> {
            try {
                List<Channel> imported=next.type().equals("xtream")?source.xtreamSection(next.server(),next.user(),next.password(),"tv",this::progress):M3uSeries.load(source,next.server(),this::progress);
                if(isDestroyed() || epoch!=sourceEpoch) return;
                LibraryStore store=new LibraryStore(this);
                if(sameSource && next.type().equals("xtream") && new java.io.File(getFilesDir(),"catalog.current").isFile()) store.updateSection("tv",imported);
                else store.save(imported,savedFavorites);
                if(!sameSource) store.forgetWatched();
                new TvAccountStore(this).save(next);
                android.content.SharedPreferences.Editor flags=getPreferences(MODE_PRIVATE).edit().putBoolean("loaded-tv",true);
                if(!sameSource || !next.type().equals("xtream")) flags.putBoolean("loaded-movie",!next.type().equals("xtream")).putBoolean("loaded-series",!next.type().equals("xtream")); flags.apply();
                runOnUiThread(() -> {
                    if(isDestroyed() || epoch!=sourceEpoch) return;
                    TvBrowseState current=location(); account=next; quietRetries=0; catalogs.clear(); preparedCatalogs.clear(); prefetched=false; panelSeriesChecked=false; newMovies=null; newSeries=null; stations=Collections.emptyList(); homeReady=false; if(!sameSource) { unfinished=Collections.emptyList(); watched=Collections.emptyMap(); } homeRequest++; busy=false; refreshing=false;
                    if(sameSource && !current.home()) restoreLocation(current);
                    else if(sameSource) showHome();
                    else { navigationStore().edit().remove("location").remove("last-browse").remove("section-tv").remove("section-movie").remove("section-series").apply(); section="tv"; group=""; query=""; seriesTitle=""; seriesFolderUrl=""; parentLocation=null; pendingLocation=null; catalogGrid=false; home=false; openInitialTv(); }
                    // What was actually loaded (and what the panel said about series) is shown, so problems are visible on the TV.
                    if(next.type().equals("m3u") && !M3uSeries.report.isEmpty()) { String report=M3uSeries.report; Toast.makeText(this,report,Toast.LENGTH_LONG).show(); ui.postDelayed(() -> { if(!isDestroyed()) status.setText(report); },1500); }
                });
                if(next.type().equals("m3u")) completeLiveGroups(next,epoch);
            } catch(Exception failure) {
                runOnUiThread(() -> {
                    if(isDestroyed() || epoch!=sourceEpoch) return;
                    refreshing=false; busy=false;
                    // A background refresh with a saved library is not worth a dialog: keep watching, try again quietly later.
                    if(saved) {
                        status.setText("Dostawca chwilowo nie odpowiada · korzystasz z zapisanej biblioteki.");
                        if(quietRetries++<2) ui.postDelayed(() -> { if(!isDestroyed() && !busy && !refreshing && next.equals(account)) importSource(next,true); },60000);
                        if(quiet) return;
                    } else status.setText("Nie udało się połączyć ze źródłem.");
                    error("Serwer dostawcy nie odpowiedział.\n\n"+describe(failure)+"\n\nSpróbuj ponownie za chwilę (Opcje → Odśwież źródło).");
                });
            }
        });
    }
    /** A plain-language reason for a failed source download. */
    private static String describe(Exception failure) {
        String message=failure.getMessage()==null?"":failure.getMessage();
        if(failure instanceof java.net.SocketTimeoutException || failure instanceof java.io.InterruptedIOException && message.equalsIgnoreCase("timeout") || message.startsWith("Upłynął czas"))
            return "Lista nie dotarła na czas — serwer jest przeciążony lub połączenie jest wolne.";
        if(failure instanceof java.net.UnknownHostException) return "Brak internetu albo nieprawidłowy adres serwera.";
        if(failure instanceof java.net.ConnectException) return "Serwer odrzucił połączenie.";
        return message.isEmpty()?failure.getClass().getSimpleName():message;
    }
    private void openInitialTv() { catalogReady=false; items=new ArrayList<>(); shown=new ArrayList<>(); groups=new ArrayList<>(); showCatalog(); load("tv"); }
    private void completeLiveGroups(TvAccountStore.Account expected,int epoch) {
        try {
            LibraryStore store=new LibraryStore(this); List<Channel> current=store.loadSection("tv",new HashSet<>());
            List<Channel> complete=source.liveInProviderOrder(expected.server(),current);
            if(complete.isEmpty() || epoch!=sourceEpoch || isDestroyed()) return;
            store.updateSection("tv",complete);
            runOnUiThread(() -> { if(isDestroyed() || epoch!=sourceEpoch || !expected.equals(account)) return; catalogs.remove("tv"); preparedCatalogs.remove("tv"); if(foreground && !home && section.equals("tv")) { TvBrowseState before=location(); restoreLocation(before); status.setText("Uzupełniono brakujące bukiety TV z panelu dostawcy."); } });
        } catch(Exception ignored) { /* A valid M3U remains usable when the optional panel is unavailable. */ }
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        int code=event.getKeyCode();
        if(menu!=null && menu.hasFocus() && code==KeyEvent.KEYCODE_DPAD_RIGHT) { if(event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0) focusContent(); return true; }
        if(home && showcase!=null && showcase.hasFocus() && code==KeyEvent.KEYCODE_DPAD_LEFT && showcase.atStart()) { if(event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0) focusNavigation(); return true; }
        if(rail!=null && rail.hasFocus() && code==KeyEvent.KEYCODE_DPAD_LEFT) { if(event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0) focusNavigation(); return true; }
        // The category list is reached only on purpose: Left on the first card of a shelf. It never takes initial focus,
        // so returning from a category grid restores the previously selected card.
        if(code==KeyEvent.KEYCODE_DPAD_LEFT && rail!=null && shelves!=null && shelves.hasFocus() && shelves.index()==0) {
            if(event.getAction()==KeyEvent.ACTION_DOWN) { rail.setFocusable(true); rail.requestFocus(); }
            return true;
        }
        if((!home || showcase!=null) && (code==KeyEvent.KEYCODE_MEDIA_PLAY || code==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)) {
            if(event.getAction()==KeyEvent.ACTION_UP && !event.isCanceled()) { Channel selected=home?showcase.selected():selected(); if(selected!=null) openCard(selected); }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }
    @Override public boolean onKeyUp(int code,KeyEvent event) {
        if(!home && (code==KeyEvent.KEYCODE_MENU || code==KeyEvent.KEYCODE_INFO)) { if(shelves!=null || contentView().hasFocus()) { Channel selected=selected(); if(selected!=null) options(selected); } else catalogOptions(); return true; }
        if(home && code==KeyEvent.KEYCODE_MENU) { homeOptions(); return true; }
        return super.onKeyUp(code,event);
    }
    @Override public void onBackPressed() {
        if(busy) { status.setText("Trwa pobieranie biblioteki…"); return; }
        if(rail!=null && rail.hasFocus() && shelves!=null) { shelves.focusCurrent(); return; } // Back closes the category list
        if(!home && parentLocation!=null) { restoreLocation(parentLocation); return; }
        if(livePreview!=null && livePreview.panel.hasFocus()) { list.requestFocus(); return; }
        if(!home && list!=null && contentView().hasFocus() && bouquets.getVisibility()==View.VISIBLE) { bouquets.setSelection(group.isEmpty()?0:Math.max(0,groups.indexOf(group)+1)); bouquets.requestFocus(); return; }
        if(!home) {
            rememberLocation(); if(menu!=null && !menu.hasFocus()) { focusNavigation(); return; } showHome(); return;
        }
        new Ui.Dialog(this).setTitle("Zamknąć OKTV Player?").setPositiveButton("Wyjście",(d,w) -> finish()).setNegativeButton("Zostań",null).show();
    }
    @Override protected void onResume() {
        super.onResume(); foreground=true; GuideRepository.get(this).addListener(guideFeedReady); scheduleGuides(); ui.postDelayed(this::prefetchLibrary,2500); // resumes background preparation paused for playback
        ImageLoader.get(this).resume(page);
        if(livePreview!=null) livePreview.resume();
        if(home && showcase!=null) loadHome(); if(!home && !busy && pausedLocation!=null) { pendingLocation=pausedLocation; if(shelves!=null) filter(); else restoreContent(pendingLocation); } pausedLocation=null;
        worker.execute(() -> { try { Set<String> saved=new LibraryStore(this).loadFavorites(); runOnUiThread(() -> { if(!isDestroyed() && !favorites.equals(saved)) { favorites.clear(); favorites.addAll(saved); if(!home) filter(); } }); } catch(Exception ignored) {} });
    }
    @Override protected void onPause() { pausedLocation=location(); rememberLocation(); foreground=false; GuideRepository.get(this).removeListener(guideFeedReady); ui.removeCallbacks(guideRows); if(livePreview!=null) livePreview.pause(); ImageLoader.get(this).pause(page); if(phoneSetup!=null) phoneSetup.close(); super.onPause(); }
    @Override protected void onDestroy() { generation++; homeRequest++; sourceEpoch++; ui.removeCallbacksAndMessages(null); if(livePreview!=null) livePreview.destroy(); source.cancel(); facts.close(); homeWorker.shutdown(); worker.shutdown(); prefetcher.shutdown(); sourceWorker.shutdownNow(); super.onDestroy(); }
    @Override protected void onSaveInstanceState(Bundle state) { state.putString("location",json.toJson(pendingLocation!=null?pendingLocation:location())); super.onSaveInstanceState(state); }
}
