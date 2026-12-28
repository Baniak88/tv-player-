package pl.tvplayer;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import androidx.recyclerview.widget.*;
import java.util.*;

/** Virtualised category shelves with explicit remote focus between horizontal rows. */
final class TvShelfView extends RecyclerView {
    interface Actions {
        void selected(Channel channel,String shelf,int index);
        void open(Channel channel);
        void more(TvShelfCatalog.Shelf shelf);
        void options(Channel channel);
        void navigation();
    }

    private final Actions actions;
    private final LinearLayoutManager vertical;
    private List<TvShelfCatalog.Shelf> shelves=Collections.emptyList();
    private final Map<String,Integer> rowPositions=new HashMap<>();
    private String selectedShelf="";
    private int selectedIndex,focusGeneration;
    private boolean mounting;
    /** Last focus-restore steps, read by instrumentation tests when a restore fails. */
    static final java.util.ArrayDeque<String> TRACE=new java.util.ArrayDeque<>();
    static void trace(String line) { if(!BuildConfig.DEBUG) return; synchronized(TRACE) { TRACE.addLast(android.os.SystemClock.uptimeMillis()%100000+" "+line); while(TRACE.size()>160) TRACE.removeFirst(); } }
    private Channel selectedChannel;
    /** Poster cards are expensive to build: rows hand them on to each other instead of building new ones. */
    private final RecycledViewPool cardPool=new RecycledViewPool();
    private final ShelfAdapter adapter=new ShelfAdapter();
    TvShelfView(Context context,Actions actions) {
        super(context); this.actions=actions;
        vertical=new LinearLayoutManager(context); setLayoutManager(vertical); setAdapter(adapter);
        setItemAnimator(null); setItemViewCacheSize(4); cardPool.setMaxRecycledViews(0,24); setHasFixedSize(false); setClipToPadding(false); setPadding(0,0,0,dp(12));
        setDescendantFocusability(FOCUS_AFTER_DESCENDANTS); setFocusable(false);
    }
    /** Room below the last row, so that it can stand at the top like every other row. */
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) { super.onSizeChanged(w,h,oldW,oldH); int room=Math.max(dp(12),h-cardsHeight()-dp(28)); if(room!=getPaddingBottom()) post(() -> setPadding(0,0,0,room)); }
    private int dp(int n) { return Ui.dp(getContext(),n); }
    private boolean compact() { return getResources().getDisplayMetrics().heightPixels/getResources().getDisplayMetrics().density<650; }
    /** Section tiles share the full row width; posters keep the 2:3 shape of film artwork. */
    private int tileWidth() { int width=getWidth()-getPaddingLeft()-getPaddingRight(); return width>0?Math.max(dp(180),(width-dp(56))/3):dp(compact()?270:380); }
    private int tileHeight() { return dp(compact()?76:100); }
    private int posterWidth() { return dp(compact()?98:132); }
    private int artworkHeight() { return posterWidth()*3/2; }
    private int titleLines() { return 1; }
    private int cardsHeight() { return artworkHeight()+dp(8+10+6+6)+Math.round(20*getResources().getDisplayMetrics().scaledDensity); }
    private TextView text(String value,int size,int color) { return Ui.text(getContext(),value,size,color); }
    void submit(List<TvShelfCatalog.Shelf> rows,TvBrowseState anchor,boolean focus) {
        // Rebinding replaces every card; if a card held (or was about to receive) focus, give it back afterwards.
        boolean keep=hasFocus() || mounting; trace("submit rows="+rows.size()+" focus="+focus+" keep="+keep+" anchor="+(anchor==null?"null":anchor.shelfKey()+"/"+anchor.shelfIndex()));
        shelves=rows; if(anchor!=null) { selectedShelf=anchor.shelfKey(); selectedIndex=anchor.shelfIndex(); }
        if(shelves.stream().noneMatch(row -> row.key().equals(selectedShelf))) { selectedShelf=shelves.isEmpty()?"":shelves.get(0).key(); selectedIndex=0; }
        adapter.notifyDataSetChanged();
        if(anchor!=null) vertical.scrollToPositionWithOffset(anchor.firstVisible(),anchor.top());
        if((focus || keep) && !shelves.isEmpty()) focus(selectedShelf,selectedIndex,anchor);
    }
    Channel selected() { return selectedChannel; }
    String shelf() { return selectedShelf; }
    int index() { return selectedIndex; }
    int firstVisible() { return Math.max(0,vertical.findFirstVisibleItemPosition()); }
    int offset() { View first=vertical.findViewByPosition(firstVisible()); return first==null?0:first.getTop(); }
    int horizontalFirst() { Row row=currentRow(); return row==null?0:Math.max(0,row.layout.findFirstVisibleItemPosition()); }
    int horizontalOffset() { Row row=currentRow(); if(row==null) return 0; View first=row.layout.findViewByPosition(horizontalFirst()); return first==null?0:first.getLeft(); }
    private Row currentRow() { int row=rowIndex(selectedShelf); ViewHolder holder=findViewHolderForAdapterPosition(row+1); return holder instanceof Row?(Row)holder:null; }
    private int rowIndex(String key) { for(int i=0;i<shelves.size();i++) if(shelves.get(i).key().equals(key)) return i; return 0; }
    void focusCurrent() { if(!shelves.isEmpty()) focus(selectedShelf,selectedIndex,null); }
    private void focus(String key,int index,TvBrowseState anchor) {
        if(shelves.isEmpty()) return;
        int row=rowIndex(key),request=++focusGeneration; mounting=true;
        if(anchor==null) vertical.scrollToPositionWithOffset(row+1,0);
        mountFocus(row,index,anchor,request,0);
    }
    private void mountFocus(int rowIndex,int index,TvBrowseState anchor,int request,int attempt) {
        postDelayed(() -> {
            if(request!=focusGeneration) { trace("mount superseded "+request); return; }
            if(!isAttachedToWindow() || attempt>60) { mounting=false; return; }
            ViewHolder holder=findViewHolderForAdapterPosition(rowIndex+1);
            if(!(holder instanceof Row row)) { vertical.scrollToPositionWithOffset(rowIndex+1,0); mountFocus(rowIndex,index,anchor,request,attempt+1); return; }
            TvShelfCatalog.Shelf shelf=shelves.get(rowIndex); int target=Math.min(index,shelf.channels().size()+(shelf.more()?1:0)-1);
            if(target<0) { mounting=false; return; }
            if(anchor!=null && attempt==0) row.layout.scrollToPositionWithOffset(anchor.categoryFirst(),anchor.categoryTop());
            ViewHolder card=row.cards.findViewHolderForAdapterPosition(target);
            if(BuildConfig.DEBUG) trace("mountFocus attempt="+attempt+" row="+rowIndex+" target="+target+" cards="+row.cards.getWidth()+"x"+row.cards.getHeight()+" attached="+row.cards.isAttachedToWindow()+" children="+row.cards.getChildCount()+" items="+(row.cards.getAdapter()==null?-1:row.cards.getAdapter().getItemCount())+" vis="+row.layout.findFirstVisibleItemPosition()+"-"+row.layout.findLastVisibleItemPosition()+" req="+row.cards.isLayoutRequested()+"/"+isLayoutRequested()+" rowTop="+row.itemView.getTop()+" suppressed="+row.cards.isLayoutSuppressed()+" computing="+row.cards.isComputingLayout()+" pending="+row.cards.hasPendingAdapterUpdates()+" kids="+childPositions(row.cards)+" shown="+isShown()+" card="+(card==null?"null":card.itemView.getWidth()+"x"+card.itemView.getHeight()+" vis="+card.itemView.isShown()+" focusable="+card.itemView.isFocusable())+" focus="+findFocus());
            if(card==null || card.itemView.getWidth()==0) {
                // Offset scrolling to the very last card can leave it unlaid when the row is narrower than the screen;
                // alternate with a plain "make visible" scroll, which always lays the target out.
                int first=row.layout.findFirstVisibleItemPosition(),last=row.layout.findLastVisibleItemPosition();
                if(first!=NO_POSITION && attempt<4) {
                    // Scroll directly (no layout pass needed): the row has been seen to ignore scrollToPosition here.
                    int step=posterWidth()+dp(14); row.cards.scrollBy(target>last?step*(target-last+1):target<first?-step*(first-target+1):0,0);
                    ViewHolder now=row.cards.findViewHolderForAdapterPosition(target);
                    trace("scrollBy first="+first+" last="+last+" now="+(now==null?"null":now.itemView.getLeft()));
                    if(now!=null && now.itemView.getWidth()>0 && now.itemView.requestFocus() && now.itemView.hasFocus()) { mounting=false; return; }
                    mountFocus(rowIndex,index,null,request,attempt+1); return;
                }
                if(attempt>=3 && attempt%3==0) { // the row ignored the scroll: rebind it at the target
                    rowPositions.put(shelf.key(),Math.max(0,target-2)); row.cards.suppressLayout(false); adapter.notifyItemChanged(rowIndex+1);
                } else if(attempt%2==0) row.cards.scrollToPosition(target); else row.layout.scrollToPositionWithOffset(Math.max(0,target-2),0);
                row.cards.requestLayout(); mountFocus(rowIndex,index,null,request,attempt+1); return;
            }
            // A card that is not laid out yet can refuse focus; keep trying instead of leaving focus elsewhere.
            if(!card.itemView.requestFocus() || !card.itemView.hasFocus()) mountFocus(rowIndex,index,null,request,attempt+1); else mounting=false;
        },attempt==0?0:32);
    }
    private static String childPositions(RecyclerView view) {
        StringBuilder out=new StringBuilder(); for(int i=0;i<view.getChildCount();i++) { View child=view.getChildAt(i); ViewHolder holder=view.getChildViewHolder(child); out.append(holder.getLayoutPosition()).append(holder.getBindingAdapterPosition()==NO_POSITION?"!":"").append('@').append(child.getLeft()).append(child.getVisibility()==VISIBLE?"":"h").append(','); }
        return out.toString();
    }
    static String shortcutLine(String url) {
        switch(url) {
            case "section:tv": return "Kanały i program TV";
            case "section:movie": return "Kategorie i Moja lista";
            case "section:series": return "Sezony i odcinki";
            default: return "";
        }
    }
    private StateListDrawable tileBackground() {
        LayerDrawable focused=new LayerDrawable(new android.graphics.drawable.Drawable[]{Look.active(getContext(),18),Look.frame(getContext(),18,0)});
        return Look.states(focused,Ui.shape(getContext(),0x4DFFFFFF,18,0),Look.glass(getContext(),18));
    }
    private final class Row extends ViewHolder {
        TextView title,more; LinearLayout header; RecyclerView cards; LinearLayoutManager layout;
        Row(LinearLayout view) {
            super(view); view.setOrientation(LinearLayout.VERTICAL); view.setPadding(0,dp(14),0,dp(6));
            // Title on the left, "Zobacz więcej" on the right (the last card of the row opens the same list with the remote).
            header=new LinearLayout(getContext()); header.setGravity(Gravity.CENTER_VERTICAL);
            title=text("",20,Ui.TEXT); title.setTypeface(null,Typeface.BOLD); title.setSingleLine(true); title.setEllipsize(android.text.TextUtils.TruncateAt.END); title.setPadding(dp(8),0,dp(8),0); header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
            more=text("Zobacz więcej",14,Ui.TV_GOLD); more.setTypeface(null,Typeface.BOLD); more.setPadding(dp(8),0,dp(12),0); more.setFocusable(false); header.addView(more);
            view.addView(header,new LinearLayout.LayoutParams(-1,-2));
            cards=new RecyclerView(getContext()); layout=new LinearLayoutManager(getContext(),RecyclerView.HORIZONTAL,false); cards.setLayoutManager(layout); cards.setRecycledViewPool(cardPool); cards.setItemAnimator(null); cards.setClipToPadding(false); cards.setPadding(dp(8),dp(10),dp(8),dp(6)); cards.setFocusable(false);
            view.addView(cards,new LinearLayout.LayoutParams(-1,cardsHeight()));
        }
    }
    private final class Card extends ViewHolder {
        LinearLayout view,tileBox,tileCopy; FrameLayout stage; PosterImage image; ImageView tileIcon; TextView title,placeholder,badge,tileTitle,tileCount,tileCaption; View[] stack=new View[2];
        Card(LinearLayout view) {
            super(view); this.view=view; view.setOrientation(LinearLayout.VERTICAL); view.setFocusable(true); view.setFocusableInTouchMode(true); view.setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS); view.setClipChildren(false); view.setClipToPadding(false);
            // Poster: two thin sheets peek out behind a series, the frame and the play mark follow the card's focus.
            stage=new FrameLayout(getContext()); stage.setClipChildren(false); stage.setDuplicateParentStateEnabled(true);
            for(int i=0;i<2;i++) { stack[i]=new View(getContext()); stack[i].setBackground(Ui.shape(getContext(),i==0?0x33FFFFFF:0x66FFFFFF,10,0)); FrameLayout.LayoutParams sheet=new FrameLayout.LayoutParams(-1,dp(30)); sheet.topMargin=dp(i*4); sheet.leftMargin=sheet.rightMargin=dp(i==0?16:8); stage.addView(stack[i],sheet); }
            FrameLayout art=new FrameLayout(getContext()); art.setBackground(Ui.shape(getContext(),Ui.SURFACE_HIGH,12,0)); art.setClipToOutline(true); art.setDuplicateParentStateEnabled(true);
            placeholder=text("",15,Ui.MUTED); placeholder.setGravity(Gravity.CENTER); placeholder.setPadding(dp(10),dp(10),dp(10),dp(10)); placeholder.setMaxLines(4); placeholder.setEllipsize(android.text.TextUtils.TruncateAt.END); art.addView(placeholder,new FrameLayout.LayoutParams(-1,-1));
            image=new PosterImage(getContext()) ; art.addView(image,new FrameLayout.LayoutParams(-1,-1));
            badge=text("Serial",11,0xFF1A2408); badge.setTypeface(null,Typeface.BOLD); badge.setPadding(dp(8),dp(2),dp(8),dp(3)); badge.setBackground(Ui.shape(getContext(),0xFFD3F36B,9,0)); FrameLayout.LayoutParams badgeSize=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.START); badgeSize.topMargin=badgeSize.leftMargin=dp(8); art.addView(badge,badgeSize);
            FrameLayout.LayoutParams artSize=new FrameLayout.LayoutParams(-1,-1); artSize.topMargin=dp(8); stage.addView(art,artSize);
            View frame=new View(getContext()); frame.setDuplicateParentStateEnabled(true); StateListDrawable ring=new StateListDrawable(); ring.addState(new int[]{android.R.attr.state_focused},Look.frame(getContext(),13,0)); ring.addState(new int[]{},Ui.shape(getContext(),0,12,0x24FFFFFF)); frame.setBackground(ring); stage.addView(frame,new FrameLayout.LayoutParams(artSize));
            View play=new View(getContext()); play.setDuplicateParentStateEnabled(true); StateListDrawable mark=new StateListDrawable(); mark.addState(new int[]{android.R.attr.state_focused},new Look.Play(dp(38),Ui.TV_GOLD,Ui.ON_ACCENT)); mark.addState(new int[]{},new ColorDrawable(0)); play.setBackground(mark);
            FrameLayout.LayoutParams playSize=new FrameLayout.LayoutParams(dp(38),dp(38),Gravity.CENTER); playSize.topMargin=dp(4); stage.addView(play,playSize); view.addView(stage,new LinearLayout.LayoutParams(-1,artworkHeight()+dp(8)));
            title=text("",14,Ui.MUTED); title.setTextColor(new android.content.res.ColorStateList(new int[][]{new int[]{android.R.attr.state_focused},new int[]{}},new int[]{Ui.TEXT,Ui.SOFT})); title.setDuplicateParentStateEnabled(true); title.setGravity(Gravity.CENTER_HORIZONTAL); title.setMaxLines(titleLines()); title.setEllipsize(android.text.TextUtils.TruncateAt.END); title.setPadding(0,dp(6),0,0); view.addView(title,new LinearLayout.LayoutParams(-1,-2));
            // Section tile on the home screen: a round icon, the section name and how much is inside.
            tileBox=new LinearLayout(getContext()); tileBox.setGravity(Gravity.CENTER_VERTICAL); tileBox.setVisibility(GONE);
            tileIcon=new ImageView(getContext()); tileIcon.setScaleType(ImageView.ScaleType.CENTER); tileIcon.setBackground(Ui.shape(getContext(),Look.WELL,30,0)); tileBox.addView(tileIcon);
            tileCopy=new LinearLayout(getContext()); tileCopy.setOrientation(LinearLayout.VERTICAL);
            tileTitle=text("",19,Ui.TEXT); tileTitle.setTypeface(null,Typeface.BOLD); tileTitle.setSingleLine(true); tileTitle.setEllipsize(android.text.TextUtils.TruncateAt.END); tileCopy.addView(tileTitle);
            tileCount=text("",14,Ui.TV_GOLD); tileCount.setSingleLine(true); tileCount.setEllipsize(android.text.TextUtils.TruncateAt.END); tileCopy.addView(tileCount);
            tileCaption=text("",14,Ui.SOFT); tileCaption.setSingleLine(true); tileCaption.setEllipsize(android.text.TextUtils.TruncateAt.END); tileCopy.addView(tileCaption); tileBox.addView(tileCopy);
            view.addView(tileBox,new LinearLayout.LayoutParams(-1,-1));
            RecyclerView.LayoutParams size=new RecyclerView.LayoutParams(posterWidth(),-1); size.rightMargin=dp(14); view.setLayoutParams(size);
        }
    }
    private final class ShelfAdapter extends RecyclerView.Adapter<ViewHolder> {
        @Override public int getItemCount() { return shelves.isEmpty()?0:shelves.size()+1; }
        @Override public int getItemViewType(int position) { return position==0?0:1; }
        @Override public ViewHolder onCreateViewHolder(ViewGroup parent,int type) {
            LinearLayout view=new LinearLayout(getContext()); view.setLayoutParams(new RecyclerView.LayoutParams(-1,type==0?0:-2));
            // Position 0 is an empty spacer: the title banner is a fixed view above the shelves, saved scroll positions keep their numbering.
            return type==0?new ViewHolder(view) {}:new Row(view);
        }
        @Override public void onBindViewHolder(ViewHolder holder,int position) {
            if(!(holder instanceof Row row)) return;
            TvShelfCatalog.Shelf shelf=shelves.get(position-1); row.title.setText(TvActivity.bouquetLabel(shelf.title())[1]+"   ›");
            boolean shortcuts=!shelf.channels().isEmpty() && shelf.channels().get(0).kind().equals("shortcut");
            // Section tiles sit centred as one symmetric group; content shelves start at the left edge.
            row.header.setVisibility(shortcuts?GONE:VISIBLE); row.more.setOnClickListener(v -> actions.more(shelf)); row.more.setVisibility(shelf.more()?VISIBLE:GONE); ((LinearLayout)row.itemView).setGravity(shortcuts?Gravity.CENTER_HORIZONTAL:Gravity.START);
            row.itemView.setPadding(0,dp(shortcuts?0:6),0,0);
            row.cards.setClipChildren(false); ((ViewGroup)row.itemView).setClipChildren(false); row.cards.setPadding(dp(shortcuts?0:8),dp(shortcuts?8:10),dp(shortcuts?0:8),dp(6)); row.cards.getLayoutParams().width=-1; row.cards.getLayoutParams().height=shortcuts?tileHeight()+dp(14):cardsHeight(); row.cards.requestLayout();
            row.cards.swapAdapter(new CardAdapter(shelf,position-1,shortcuts),true); row.layout.scrollToPositionWithOffset(rowPositions.getOrDefault(shelf.key(),0),0);
        }
    }
    private final class CardAdapter extends RecyclerView.Adapter<Card> {
        final TvShelfCatalog.Shelf shelf; final int rowIndex; final boolean shortcuts;
        CardAdapter(TvShelfCatalog.Shelf shelf,int rowIndex,boolean shortcuts) { this.shelf=shelf; this.rowIndex=rowIndex; this.shortcuts=shortcuts; }
        @Override public int getItemCount() { return shelf.channels().size()+(shelf.more()?1:0); }
        @Override public int getItemViewType(int position) { return shortcuts?1:0; }
        @Override public Card onCreateViewHolder(ViewGroup parent,int type) { return new Card(new LinearLayout(getContext())); }
        @Override public void onBindViewHolder(Card card,int position) {
            Channel channel=position<shelf.channels().size()?shelf.channels().get(position):null;
            boolean tile=shortcuts && channel!=null,folder=channel!=null && channel.kind().equals("series"); RecyclerView.LayoutParams size=(RecyclerView.LayoutParams)card.view.getLayoutParams();
            size.width=tile?tileWidth():posterWidth(); size.height=tile?tileHeight():-1; size.leftMargin=tile?dp(8):0; size.rightMargin=dp(tile?8:14); size.bottomMargin=0;
            card.stage.setVisibility(tile?GONE:VISIBLE); card.title.setVisibility(tile?GONE:VISIBLE); card.tileBox.setVisibility(tile?VISIBLE:GONE);
            for(View sheet:card.stack) sheet.setVisibility(folder?VISIBLE:GONE); card.badge.setVisibility(GONE); // the sheets behind the poster already say that it opens into episodes

            ImageLoader.get(getContext()).load(tile || channel==null?"":channel.logo(),card.image,dp(132),dp(180));
            // A reused card may still carry the focus zoom of the title it showed before.
            View zoomed=shortcuts?card.view:card.stage; zoomed.animate().cancel(); float rest=card.view.isFocused()?(shortcuts?1.03f:1.06f):1f; zoomed.setScaleX(rest); zoomed.setScaleY(rest);
            if(tile) {
                boolean upright=false; int icon=dp(upright?46:compact()?48:58);
                card.view.setBackground(tileBackground()); card.view.setPadding(dp(upright?6:16),0,dp(upright?6:14),0);
                card.tileTitle.setText(channel.name()); card.tileTitle.setTextSize(upright?15:compact()?18:21);
                card.tileCount.setText(channel.group()); card.tileCount.setVisibility(channel.group().isEmpty()?GONE:VISIBLE); card.tileCount.setTextSize(upright?12:14);
                card.tileCaption.setText(shortcutLine(channel.url())); card.tileCaption.setVisibility(upright || !channel.group().isEmpty()?GONE:VISIBLE);
                card.tileIcon.setImageDrawable(new TvTileIcon(TvTileIcon.kind(channel.url()),dp(upright?22:compact()?24:30),Ui.TV_GOLD));
                card.tileBox.setOrientation(upright?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL); card.tileBox.setGravity(upright?Gravity.CENTER:Gravity.CENTER_VERTICAL);
                LinearLayout.LayoutParams iconSize=new LinearLayout.LayoutParams(icon,icon); iconSize.rightMargin=dp(upright?0:14); iconSize.bottomMargin=dp(upright?8:0); card.tileIcon.setLayoutParams(iconSize);
                card.tileCopy.setLayoutParams(upright?new LinearLayout.LayoutParams(-1,-2):new LinearLayout.LayoutParams(0,-2,1)); card.tileCopy.setGravity(upright?Gravity.CENTER_HORIZONTAL:Gravity.START);
            } else {
                card.view.setBackground(null); card.view.setPadding(0,0,0,0); card.stage.getLayoutParams().height=artworkHeight()+dp(8);
                card.placeholder.setTextSize(channel==null?30:14); card.placeholder.setText(channel==null?"→":NewestTitles.bare(channel.name())[1]); card.title.setMaxLines(titleLines());
            }
            card.title.setText(channel==null?"Pokaż wszystkie · "+Ui.count(shelf.total()):NewestTitles.bare(channel.name())[1]);
            card.view.setContentDescription(channel==null?"Pokaż wszystkie: "+shelf.title():channel.name());
            card.view.setOnClickListener(v -> { int current=card.getBindingAdapterPosition(); if(current==RecyclerView.NO_POSITION) return; if(current>=shelf.channels().size()) actions.more(shelf); else actions.open(shelf.channels().get(current)); });
            card.view.setOnLongClickListener(v -> { int current=card.getBindingAdapterPosition(); if(current>=0 && current<shelf.channels().size()) actions.options(shelf.channels().get(current)); return true; });
            card.view.setOnFocusChangeListener((v,focused) -> { View grown=shortcuts?v:card.stage; float scale=focused?(shortcuts?1.03f:1.06f):1f; grown.animate().scaleX(scale).scaleY(scale).setDuration(140).start(); int current=card.getBindingAdapterPosition(); if(focused && current>=0) { Channel selected=current<shelf.channels().size()?shelf.channels().get(current):null; selectedShelf=shelf.key(); selectedIndex=current; selectedChannel=selected; rowPositions.put(shelf.key(),current); actions.selected(selected,shelf.key(),current); } });
            card.view.setOnKeyListener((v,code,event) -> {
                if(code!=KeyEvent.KEYCODE_DPAD_UP && code!=KeyEvent.KEYCODE_DPAD_DOWN) return false;
                int target=rowIndex+(code==KeyEvent.KEYCODE_DPAD_UP?-1:1);
                if(event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0) {
                    if(target<0) actions.navigation(); else if(target<shelves.size()) focus(shelves.get(target).key(),rowPositions.getOrDefault(shelves.get(target).key(),Math.max(0,card.getBindingAdapterPosition())),null);
                }
                return true;
            });
        }
    }
}
